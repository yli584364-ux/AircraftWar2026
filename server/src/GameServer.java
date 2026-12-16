import java.io.*;
import java.net.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;

/** A connection owns one seat for its entire lifetime. */
public final class GameServer {
    private static final Map<String, Room> rooms = new ConcurrentHashMap<>();
    private static final Set<String> difficulties = Set.of("EASY", "NORMAL", "HARD");
    private static final int ROUND_SECONDS = 120;
    private static RankStore store;

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8888;
        store = new RankStore(Path.of(args.length > 1 ? args[1] : "scores.bin"));
        ExecutorService pool = Executors.newFixedThreadPool(32);
        try (ServerSocket listener = new ServerSocket(port)) {
            System.out.println("AircraftWar listening on " + listener.getLocalPort());
            while (true) {
                Socket socket = listener.accept();
                pool.execute(() -> serve(socket));
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private static String name(DataInputStream in) throws IOException {
        String text = in.readUTF().trim();
        if (text.isEmpty() || text.length() > 24 || text.chars().anyMatch(Character::isISOControl)) {
            throw new IOException("Invalid player name");
        }
        return text;
    }

    private static String difficulty(DataInputStream in) throws IOException {
        String text = in.readUTF();
        if (!difficulties.contains(text)) throw new IOException("Invalid difficulty");
        return text;
    }

    private static int score(DataInputStream in) throws IOException {
        int points = in.readInt();
        if (points < 0 || points % 10 != 0) throw new IOException("Invalid score");
        return points;
    }

    private static void serve(Socket socket) {
        try (socket) {
            socket.setSoTimeout(8000);
            socket.setTcpNoDelay(true);
            DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            String command = in.readUTF();
            switch (command) {
                case "CREATE", "JOIN" -> play(command, in, out);
                case "UPLOAD" -> {
                    String id = UUID.fromString(in.readUTF()).toString();
                    String level = difficulty(in);
                    String player = name(in);
                    int points = score(in);
                    long time = in.readLong();
                    store.save(new RankStore.Entry("solo:" + id, "SOLO", level, player, points, time));
                    out.writeUTF("OK");
                }
                case "TOP" -> {
                    String mode = in.readUTF();
                    List<RankStore.Entry> rows = store.top(mode, difficulty(in));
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

    private static void play(String command, DataInputStream in, DataOutputStream out) throws IOException {
        Player me = new Player(name(in));
        Room room;
        if (command.equals("CREATE")) {
            if (rooms.size() >= 16) {
                out.writeUTF("服务器房间已满");
                return;
            }
            String level = difficulty(in);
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
            out.writeUTF("OK");
            out.writeUTF(room.code);
            out.writeUTF(room.level);
            out.flush();
            while (true) {
                boolean ready = in.readBoolean();
                int points = score(in);
                int hp = in.readInt();
                if (hp < 0 || hp > 1500) throw new IOException("Invalid HP");
                State state = room.update(me, ready, points, hp);
                out.writeUTF(state.phase());
                out.writeUTF(state.rival());
                out.writeInt(state.rivalScore());
                out.writeInt(state.rivalHp());
                out.writeInt(state.seconds());
                out.writeInt(state.myScore());
                out.writeUTF(state.result());
                out.flush();
                if (!state.result().isEmpty()) break;
            }
        } finally {
            room.leave(me);
        }
    }

    private static final class Player {
        final String name;
        boolean ready;
        int score;
        int hp = 1500;
        Player(String name) { this.name = name; }
    }

    private record State(String phase, String rival, int rivalScore, int rivalHp,
                         int seconds, int myScore, String result) {}

    private static final class Room {
        final String code;
        final String level;
        final Player host;
        Player guest;
        long deadline;
        String reason = "";
        Player quitter;

        Room(String code, String level, Player host) {
            this.code = code;
            this.level = level;
            this.host = host;
        }

        synchronized boolean join(Player player) {
            if (guest != null || !reason.isEmpty()) return false;
            guest = player;
            return true;
        }

        synchronized State update(Player me, boolean ready, int points, int hp) {
            Player other = me == host ? guest : host;
            long now = System.nanoTime();
            if (reason.isEmpty()) {
                if (deadline == 0) {
                    me.ready |= ready;
                    if (guest != null && host.ready && guest.ready) {
                        deadline = now + TimeUnit.SECONDS.toNanos(ROUND_SECONDS);
                        System.out.println("START " + code + " " + level);
                    }
                } else if (now >= deadline) {
                    finish("时间到", null);
                } else {
                    if (me.hp > 0) {
                        me.score = Math.max(me.score, points);
                        me.hp = hp;
                    }
                    if (host.hp == 0 && guest.hp == 0) finish("双方阵亡", null);
                }
            }
            int remaining = (int) Math.ceil(Math.max(0, deadline - now) / 1e9);
            String phase = deadline != 0 ? "PLAY" : other != null && other.ready ? "READY" : "WAIT";
            return new State(phase, other == null ? "" : other.name, other == null ? 0 : other.score,
                    other == null ? 0 : other.hp, remaining, me.score, result(me, other));
        }

        private String result(Player me, Player other) {
            if (reason.isEmpty()) return "";
            if (deadline == 0) return "对方离开，房间已关闭";
            if (quitter != null) return quitter == me ? "已退出" : "对方退出 · 获胜";
            String verdict = me.score == other.score ? "平局" : me.score > other.score ? "获胜" : "落败";
            return reason + " · " + verdict;
        }

        synchronized void leave(Player me) {
            if (reason.isEmpty()) finish("断开连接", me);
        }

        private void finish(String cause, Player dropped) {
            reason = cause;
            quitter = dropped;
            rooms.remove(code, this);
            if (deadline == 0) return;
            System.out.println("END " + code + " " + cause + " " + host.score + "/" + guest.score);
            if (dropped != null) return;
            String key = "match:" + UUID.randomUUID();
            long now = System.currentTimeMillis();
            try {
                store.save(new RankStore.Entry(key + ":1", "DUEL", level, host.name, host.score, now),
                        new RankStore.Entry(key + ":2", "DUEL", level, guest.name, guest.score, now));
            } catch (IOException error) {
                reason += "（存榜失败）";
                System.err.println(error);
            }
        }
    }
}
