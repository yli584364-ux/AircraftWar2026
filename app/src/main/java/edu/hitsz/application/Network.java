package edu.hitsz.application;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;

/** 管理 Android 端的服务器配置和联机连接。对战线程只交换数据，页面通过监听接口接收变化。 */
final class Network {
    static final String HOST = "server";
    static final String NAME = "nickname";
    static final String ROOM = "room";

    /** 取得本应用名为 online 的私有偏好设置，让大厅与榜单共享服务器地址和昵称。 */
    static SharedPreferences settings(Context context) {
        return context.getSharedPreferences("online", Context.MODE_PRIVATE);
    }

    /** 优先读取已保存的主机地址。默认值 10.0.2.2 用于 Android 模拟器访问宿主电脑。 */
    static String host(Context context) {
        return settings(context).getString(HOST, "10.0.2.2");
    }

    /**
     * 在后台线程把指定 Socket 连到游戏服务器。对战和在线榜单共用这组连接参数。
     * @param socket 由调用方创建并负责关闭的连接。
     * @param host 服务器 IP 或主机名，端口固定为 8888。
     * @throws IOException 建连失败或无法设置连接参数时抛出。
     */
    static void connect(Socket socket, String host) throws IOException {
        // 连接等待上限为 5 秒，建立连接后单次读等待上限为 6 秒。关闭 Nagle 算法以减少小报文等待。
        socket.connect(new InetSocketAddress(host, 8888), 5000);
        socket.setSoTimeout(6000);
        socket.setTcpNoDelay(true);
    }

    /**
     * 一次对战回复的不可变快照。code 和 level 来自入房握手，其余字段来自最近一轮交换。
     * phase 表示等待、对方准备或游戏中；result 非空时，页面优先显示结算。
     */
    record Status(String code, Difficulty level, String phase, String rival, int rivalScore,
                  int rivalHp, int seconds, int myScore, String result) {}

    /** 同一帧的得分与生命值。渲染线程发布整个对象，网络线程读取时能取得相互对应的两个值。 */
    record Progress(int score, int hp) {}

    /** 网络线程向页面报告对战状态和连接错误的接口。实现方负责把 UI 更新切换到主线程。 */
    interface Listener {
        /** 状态相较上次发生变化时调用，包括首次收到房间信息以及收到最终判决。 */
        void update(Status status);
        /** 服务器拒绝入房、连接异常或超时时调用，message 是可向玩家展示的原因。 */
        void failed(String message);
    }

    /** 一次房间会话。从建房或加入到结算始终使用同一个 Socket，关闭连接即离开该席位。 */
    static final class Match implements Runnable, AutoCloseable {
        private final Socket socket = new Socket();
        private final String host;
        private final String name;
        private final String room;
        private final Difficulty level;
        private final Listener listener;
        private volatile boolean ready;
        private volatile boolean closed;
        private volatile Progress progress = new Progress(0, 1500);

        /**
         * 记录本次连接参数，等工作线程执行 run 时再发起网络请求。
         * @param host 服务器地址。
         * @param name 当前玩家昵称。
         * @param room 空串表示创建房间，四位数字表示加入该房间。
         * @param level 房主选择的难度。加入方会使用服务器回传的房间难度。
         * @param listener 接收状态和失败消息的页面。
         */
        Match(String host, String name, String room, Difficulty level, Listener listener) {
            this.host = host;
            this.name = name;
            this.room = room;
            this.level = level;
            this.listener = listener;
        }

        /** 在主线程点击准备时设置标志，网络线程在后续请求中把该标志传给服务端。 */
        void ready() { ready = true; }
        /**
         * 由绘制线程在每帧逻辑更新后调用，将最新分数和生命发布给网络线程。
         * 数值相同时复用已有快照。将负生命值钳制到 0，符合服务端对阵亡的约定。
         */
        void report(int score, int hp) {
            Progress last = progress;
            if (score != last.score() || hp != last.hp()) {
                progress = new Progress(score, Math.max(0, hp));
            }
        }

        /**
         * 在独立线程完成握手，随后循环上报本机进度并接收对方状态。
         * 服务端返回最终结果、页面关闭连接或通信异常时退出，try 负责释放 Socket。
         */
        @Override
        public void run() {
            try (Socket connection = socket) {
                connect(connection, host);
                DataInputStream in = new DataInputStream(new BufferedInputStream(connection.getInputStream()));
                DataOutputStream out = new DataOutputStream(new BufferedOutputStream(connection.getOutputStream()));
                // 两类请求都先写命令和昵称。第三个字段由命令决定，建房传难度，加入传房间号。
                out.writeUTF(room.isEmpty() ? "CREATE" : "JOIN");
                out.writeUTF(name);
                out.writeUTF(room.isEmpty() ? level.name() : room);
                out.flush();
                String reply = in.readUTF();
                // 入房失败时服务端只发一条原因。此时继续读房间号会把明确的错误变成读流异常。
                if (!reply.equals("OK")) {
                    listener.failed(reply);
                    return;
                }
                String code = in.readUTF();
                Difficulty agreed = Difficulty.fromName(in.readUTF());
                Status previous = null;
                while (!closed) {
                    // 整轮只读取一次 volatile 引用，避免两次读取之间渲染线程恰好发布了新的一帧。
                    Progress frame = progress;
                    out.writeBoolean(ready);
                    out.writeInt(frame.score());
                    out.writeInt(frame.hp());
                    out.flush();
                    // 解码顺序必须与 GameServer.play 中写入的七个字段逐项一致。
                    Status status = new Status(code, agreed, in.readUTF(), in.readUTF(),
                            in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readUTF());
                    // 等待房间时仍需轮询，但只有数据发生变化才通知页面，避免重复刷新相同文字。
                    if (!status.equals(previous)) {
                        listener.update(status);
                        previous = status;
                    }
                    // 本机阵亡后还要等对手结束，因此以服务端返回的结算文字作为正常退出条件。
                    if (!status.result().isEmpty()) return;
                    // 每次收到回复后再等待 180 毫秒。实际两次上报的间隔还包括网络往返和处理耗时。
                    Thread.sleep(180);
                }
            } catch (IOException | IllegalArgumentException error) {
                // 页面主动关闭 Socket 也可能使正在等待的读取抛异常，这种情况下无需再次提示断线。
                if (!closed) listener.failed("连接中断，请检查服务器地址和网络");
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            }
        }

        /**
         * 先通知循环停止，再关闭 Socket 以唤醒可能正在阻塞读取的线程。
         * 页面退出和销毁都可能调用此方法，允许对同一连接重复关闭。
         */
        @Override
        public void close() {
            closed = true;
            try {
                socket.close();
            } catch (IOException ignored) {
                // The socket may have already been closed by the network thread.
            }
        }
    }
}
