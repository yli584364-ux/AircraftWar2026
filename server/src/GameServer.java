import java.io.*;
import java.net.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;

/**
 * 独立运行的对战与榜单服务端。每条对战连接只代表一名玩家。
 * 监听线程接入新连接，工作线程处理协议，Room 负责裁决，RankStore 负责落盘。
 */
public final class GameServer {
    // 以四位房间号查找房间。不同连接可同时查表，同一房间内的状态由 Room 加锁保护。
    private static final Map<String, Room> rooms = new ConcurrentHashMap<>();
    private static final Set<String> difficulties = Set.of("EASY", "NORMAL", "HARD");
    private static final int ROUND_SECONDS = 120;
    private static RankStore store;

    /**
     * 启动 TCP 服务，并持续把新连接交给 32 个工作线程处理。
     * @param args 可依次指定监听端口和榜单文件，缺省值为 8888 和 scores.bin。
     * @throws IOException 读取已有榜单、绑定端口或接收连接失败时抛出。
     */
    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8888;
        store = new RankStore(Path.of(args.length > 1 ? args[1] : "scores.bin"));
        ExecutorService pool = Executors.newFixedThreadPool(32);
        try (ServerSocket listener = new ServerSocket(port)) {
            System.out.println("AircraftWar listening on " + listener.getLocalPort());
            while (true) {
                // accept 在这里等待下一条连接。把读写工作交给线程池后，监听线程就能继续接入玩家。
                Socket socket = listener.accept();
                pool.execute(() -> serve(socket));
            }
        } finally {
            pool.shutdownNow();
        }
    }

    /** 从连接中读取昵称并去掉首尾空白。拒绝空昵称、超过 24 个 UTF-16 单元的昵称和控制字符。 */
    private static String name(DataInputStream in) throws IOException {
        String text = in.readUTF().trim();
        if (text.isEmpty() || text.length() > 24 || text.chars().anyMatch(Character::isISOControl)) {
            throw new IOException("Invalid player name");
        }
        return text;
    }

    /** 校验客户端发送的难度名，确保创建房间和查询榜单都使用约定的三档难度。 */
    private static String difficulty(DataInputStream in) throws IOException {
        String text = in.readUTF();
        if (!difficulties.contains(text)) throw new IOException("Invalid difficulty");
        return text;
    }

    /**
     * 读取并检查分数。每架敌机值 10 分，因此只接受非负且为 10 的倍数的值。
     * 这项检查只能排除明显异常的数值，实际击毁事件由客户端计算。
     */
    private static int score(DataInputStream in) throws IOException {
        int points = in.readInt();
        if (points < 0 || points % 10 != 0) throw new IOException("Invalid score");
        return points;
    }

    /**
     * 处理一条 TCP 连接。先读命令，再按该命令约定的字段顺序解析数据。
     * 对战连接在 play 中循环收发，上传或查榜完成一次请求后就关闭连接。
     * @param socket 监听线程接收到并交给当前工作线程的客户端连接。
     */
    private static void serve(Socket socket) {
        try (socket) {
            // 单次阻塞读取最多等待 8 秒。等待超时会使 play 进入 finally，释放对应席位。
            socket.setSoTimeout(8000);
            socket.setTcpNoDelay(true);
            DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            String command = in.readUTF();
            switch (command) {
                case "CREATE", "JOIN" -> play(command, in, out);
                case "UPLOAD" -> {
                    // 客户端重传时沿用原 UUID。加上 solo 前缀，避免与服务端生成的对战记录共用键空间。
                    String id = UUID.fromString(in.readUTF()).toString();
                    String level = difficulty(in);
                    String player = name(in);
                    int points = score(in);
                    long time = in.readLong();
                    store.save(new RankStore.Entry("solo:" + id, "SOLO", level, player, points, time));
                    // 存储成功后才确认。若确认在途中丢失，客户端可以用同一个标识再次提交。
                    out.writeUTF("OK");
                }
                case "TOP" -> {
                    String mode = in.readUTF();
                    List<RankStore.Entry> rows = store.top(mode, difficulty(in));
                    // 先发送记录总数，再按昵称、分数、时间的顺序逐行返回，顺序与 CloudScores.read 一致。
                    out.writeInt(rows.size());
                    for (RankStore.Entry row : rows) {
                        out.writeUTF(row.name());
                        out.writeInt(row.score());
                        out.writeLong(row.time());
                    }
                }
                default -> out.writeUTF("ERROR");
            }
            out.flush();
        } catch (EOFException | SocketException ignored) {
            // Leaving the screen closes the connection. play() releases the seat.
        } catch (IOException | IllegalArgumentException error) {
            System.err.println("Connection ended: " + error.getMessage());
        }
    }

    /**
     * 完成建房或入房握手，再为当前玩家持续交换对战状态。
     * @param command CREATE 表示房主指定难度，JOIN 表示客人提交已有房间号。
     * @param in 从本连接读取昵称、建房参数及每轮的准备状态、分数和生命值。
     * @param out 返回房间信息以及从当前玩家视角看到的局势和结算结果。
     * @throws IOException 连接异常、读取超时或字段校验失败时抛出。
     */
    private static void play(String command, DataInputStream in, DataOutputStream out) throws IOException {
        Player me = new Player(name(in));
        Room room;
        if (command.equals("CREATE")) {
            if (rooms.size() >= 16) {
                out.writeUTF("服务器房间已满");
                return;
            }
            String level = difficulty(in);
            // 房间号可能碰撞。只有 putIfAbsent 成功插入时才使用该号码，否则重新抽取。
            do {
                String code = String.valueOf(ThreadLocalRandom.current().nextInt(1000, 10000));
                room = new Room(code, level, me);
            } while (rooms.putIfAbsent(room.code, room) != null);
        } else {
            room = rooms.get(in.readUTF());
            if (room == null || !room.join(me)) {
                out.writeUTF("房间不存在或已满");
                return;
            }
        }

        try {
            // 握手成功后两端都采用房主选定的难度，加入者原先的菜单选择不会影响对局。
            out.writeUTF("OK");
            out.writeUTF(room.code);
            out.writeUTF(room.level);
            out.flush();
            while (true) {
                boolean ready = in.readBoolean();
                int points = score(in);
                int hp = in.readInt();
                if (hp < 0 || hp > 1500) throw new IOException("Invalid HP");
                // 每轮先在房间锁内完成更新并取得快照，再在锁外写网络，避免慢连接占用房间锁。
                State state = room.update(me, ready, points, hp);
                out.writeUTF(state.phase());
                out.writeUTF(state.rival());
                out.writeInt(state.rivalScore());
                out.writeInt(state.rivalHp());
                out.writeInt(state.seconds());
                out.writeInt(state.myScore());
                out.writeUTF(state.result());
                out.flush();
                // 先把结果发给当前客户端再退出；对手仍可从自己持有的 Room 引用读到最终比分。
                if (!state.result().isEmpty()) break;
            }
        } finally {
            // 主动关闭、断线、超时和正常结算都会走到这里。leave 会检查是否已经结算。
            room.leave(me);
        }
    }

    /** 记录一个席位在本局中的状态。身份由连接对应的 Player 对象确定，因此允许两个玩家同名。 */
    private static final class Player {
        final String name;
        boolean ready;
        int score;
        int hp = 1500;
        /** 创建尚未准备的玩家，初始分数为 0，生命值为 1500。 */
        Player(String name) { this.name = name; }
    }

    /**
     * 当前玩家收到的一次回复。rivalScore 属于对手，myScore 为服务器记录的本人分数。
     * result 为空表示继续交换消息，有内容时客户端显示最终结果并结束连接。
     */
    private record State(String phase, String rival, int rivalScore, int rivalHp,
                         int seconds, int myScore, String result) {}

    /** 双人房间。两个网络线程共享同一对象，加入、进度更新和离开都在这个对象上同步。 */
    private static final class Room {
        final String code;
        final String level;
        final Player host;
        Player guest;
        // deadline 为 0 表示尚未开局。开局后保存服务端单调时钟上的截止时刻，单位为纳秒。
        long deadline;
        String reason = "";
        Player quitter;

        /** 保存房间号、难度和房主，客人席位留给首个通过校验的加入请求。 */
        Room(String code, String level, Player host) {
            this.code = code;
            this.level = level;
            this.host = host;
        }

        /**
         * 原子地检查并占用第二个席位。
         * @return 加入成功时返回 true，已有客人或房间已结束时返回 false。
         */
        synchronized boolean join(Player player) {
            if (guest != null || !reason.isEmpty()) return false;
            guest = player;
            return true;
        }

        /**
         * 处理一轮上报，返回从上报者视角看到的对局快照。
         * 房间锁让两名玩家按顺序修改共享状态，避免双方同时触发开局或重复结算。
         * @param me 当前 Socket 绑定的玩家。
         * @param ready 玩家是否已按下准备按钮。
         * @param points 客户端累计得分。
         * @param hp 当前生命值，0 表示阵亡。
         * @return 对手状态、剩余秒数、本人分数和可能已经生成的结算信息。
         */
        synchronized State update(Player me, boolean ready, int points, int hp) {
            Player other = me == host ? guest : host;
            long now = System.nanoTime();
            if (reason.isEmpty()) {
                if (deadline == 0) {
                    // 准备状态一旦置为 true 就保持到开局，等待另一位玩家也完成准备。
                    me.ready |= ready;
                    if (guest != null && host.ready && guest.ready) {
                        // 第二人准备时只设置一次截止时间。双方各自在下一次收到 PLAY 时启动本地画面。
                        deadline = now + TimeUnit.SECONDS.toNanos(ROUND_SECONDS);
                        System.out.println("START " + code + " " + level);
                    }
                } else if (now >= deadline) {
                    // 时间已到时按此前接收的成绩结算，迟到的这次上报不再计入。
                    finish("时间到", null);
                } else {
                    // 允许最后一次上报同时带来加分和阵亡。此后锁定该玩家的成绩，另一人仍可继续。
                    if (me.hp > 0) {
                        me.score = Math.max(me.score, points);
                        me.hp = hp;
                    }
                    if (host.hp == 0 && guest.hp == 0) finish("双方阵亡", null);
                }
            }
            // 向上取整可让不足一秒的剩余时间显示为 1；过期后最低显示 0。
            int remaining = (int) Math.ceil(Math.max(0, deadline - now) / 1e9);
            String phase = deadline != 0 ? "PLAY" : other != null && other.ready ? "READY" : "WAIT";
            return new State(phase, other == null ? "" : other.name, other == null ? 0 : other.score,
                    other == null ? 0 : other.hp, remaining, me.score, result(me, other));
        }

        /**
         * 根据当前玩家生成结果文字。未结束时返回空串，开局前离开会关闭房间。
         * 对战中有人退出时对方获胜，正常结束时按双方得分判定胜负或平局。
         */
        private String result(Player me, Player other) {
            if (reason.isEmpty()) return "";
            if (deadline == 0) return "对方离开，房间已关闭";
            if (quitter != null) return quitter == me ? "已退出" : "对方退出 · 获胜";
            String verdict = me.score == other.score ? "平局" : me.score > other.score ? "获胜" : "落败";
            return reason + " · " + verdict;
        }

        /** 连接结束时检查房间。仅在没有最终结果时按掉线处理，避免覆盖正常胜负。 */
        synchronized void leave(Player me) {
            if (reason.isEmpty()) finish("断开连接", me);
        }

        /**
         * 在持有房间锁时完成一次结算，先撤销房间号，再决定是否记录双方成绩。
         * @param cause 结束原因，例如时间到、双方阵亡或断开连接。
         * @param dropped 退出的玩家，正常结束时为 null。
         */
        private void finish(String cause, Player dropped) {
            reason = cause;
            quitter = dropped;
            // 按房间号和对象一起删除，防止旧连接误删后来复用该号码的新房间。
            rooms.remove(code, this);
            if (deadline == 0) return;
            System.out.println("END " + code + " " + cause + " " + host.score + "/" + guest.score);
            // 弃权局只判胜负。正常对局才用同一场次标识和两个席位后缀批量写榜。
            if (dropped != null) return;
            String key = "match:" + UUID.randomUUID();
            long now = System.currentTimeMillis();
            try {
                store.save(new RankStore.Entry(key + ":1", "DUEL", level, host.name, host.score, now),
                        new RankStore.Entry(key + ":2", "DUEL", level, guest.name, guest.score, now));
            } catch (IOException error) {
                // 持久化失败时保留胜负结果，并在返回两端的结果文字中提示存榜失败。
                reason += "（存榜失败）";
                System.err.println(error);
            }
        }
    }
}
