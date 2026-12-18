import java.io.*;
import java.net.*;
import java.util.UUID;

/**
 * 用真实 TCP 连接模拟多个客户端，检查服务端协议与房间规则。
 * 测试会写入成绩，并断言榜单条数，因此需使用独立测试端口和全新的成绩文件。
 */
public final class ProtocolTest {
    private static int port;

    /** 一次对战回复中供断言使用的字段。score 和 hp 表示对手状态，mine 表示本人得分。 */
    private record Reply(String phase, String rival, int score, int hp, int mine, String result) {}

    /** 模拟一个玩家的连接。每个 Peer 拥有独立的输入输出流，可单独关闭来复现掉线。 */
    private static final class Peer implements AutoCloseable {
        private final Socket socket;
        private final DataInputStream in;
        private final DataOutputStream out;

        /** 连接本机测试服，给读取设置 4 秒超时，避免服务端没有回应时测试一直等待。 */
        Peer() throws IOException {
            socket = new Socket("127.0.0.1", port);
            socket.setSoTimeout(4000);
            in = new DataInputStream(socket.getInputStream());
            out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        }

        /**
         * 模拟房间握手。传入 null 时以困难模式建房，传入房间号时申请加入。
         * @return 成功时返回服务器确认的房间号，服务器拒绝加入时返回 null。
         */
        String enter(String code) throws IOException {
            out.writeUTF(code == null ? "CREATE" : "JOIN");
            out.writeUTF(code == null ? "甲" : "乙");
            out.writeUTF(code == null ? "HARD" : code);
            out.flush();
            if (!in.readUTF().equals("OK")) return null;
            String number = in.readUTF();
            // 客户端必须读回房主的难度，这里同时检查握手字段顺序和房间配置。
            check(in.readUTF().equals("HARD"), "room difficulty");
            return number;
        }

        /**
         * 按照正式客户端的字段顺序上报准备状态、积分和生命值，并读完一整条回复。
         * @return 便于比较双方得分、阶段及胜负的快照。
         */
        Reply send(boolean ready, int score, int hp) throws IOException {
            out.writeBoolean(ready);
            out.writeInt(score);
            out.writeInt(hp);
            out.flush();
            String phase = in.readUTF();
            String rival = in.readUTF();
            int points = in.readInt();
            int life = in.readInt();
            // 本测试不比较剩余秒数，但仍要读走这个整数，确保后面的本人分数与结果串对齐。
            in.readInt();
            return new Reply(phase, rival, points, life, in.readInt(), in.readUTF());
        }

        /** 关闭当前玩家的 Socket。退出 try 代码块时自动调用，也用于测试客人中途掉线。 */
        @Override public void close() throws IOException { socket.close(); }
    }

    /** 检查一个预期条件。条件不成立就抛出带场景名的断言错误，指出哪条协议规则未满足。 */
    private static void check(boolean valid, String what) {
        if (!valid) throw new AssertionError(what);
    }

    /**
     * 依次验证配对与锁分、掉线判胜、上传去重与榜单隔离。
     * @param args 第一个参数是独立测试服务器的端口号。
     * @throws Exception 连接失败或收发数据异常时向调用者报告失败。
     */
    public static void main(String[] args) throws Exception {
        port = Integer.parseInt(args[0]);
        // 同时打开三条连接。前两位占满房间，第三位应被拒绝。
        try (Peer a = new Peer(); Peer b = new Peer(); Peer extra = new Peer()) {
            String code = a.enter(null);
            check(a.send(true, 0, 1500).phase.equals("WAIT"), "waiting room");
            check(code.equals(b.enter(code)), "join");
            check(extra.enter(code) == null, "third player rejected");
            check(b.send(true, 0, 1500).phase.equals("PLAY"), "guest starts");
            check(a.send(true, 0, 1500).phase.equals("PLAY"), "host starts");
            // 甲先以 40 分阵亡。乙仍存活时应看见甲的最终状态，并且可以继续得分。
            a.send(true, 40, 0);
            Reply view = b.send(true, 20, 500);
            check(view.hp == 0 && view.score == 40 && view.result.isEmpty(), "keep playing");
            check(b.send(true, 40, 0).result.contains("平局"), "guest tie");
            // 两人都阵亡后再故意上报 50 分和正生命值，检查服务器仍返回已经锁定的 40 分。
            Reply end = a.send(true, 50, 10);
            check(end.result.contains("平局") && end.mine == 40, "frozen result");
        }
        // 内层 try 结束时只关闭乙的连接，让甲继续发送状态以读取掉线判决。
        try (Peer a = new Peer()) {
            String code = a.enter(null);
            try (Peer b = new Peer()) {
                b.enter(code);
                a.send(true, 0, 1500);
                b.send(true, 0, 1500);
            }
            boolean won = false;
            // 两条连接由不同线程处理，最多轮询 20 次，给服务端留出检测断开的时间。
            for (int i = 0; i < 20 && !won; i++) {
                Thread.sleep(50);
                won = a.send(true, 0, 1500).result.contains("对方退出");
            }
            check(won, "disconnect verdict");
        }
        // 模拟第一次上传的确认丢失。第二次沿用同一 UUID 和内容，服务器应再次确认。
        String id = UUID.randomUUID().toString();
        for (int attempt = 0; attempt < 2; attempt++) {
            try (Peer peer = new Peer()) {
                peer.out.writeUTF("UPLOAD");
                peer.out.writeUTF(id);
                peer.out.writeUTF("HARD");
                peer.out.writeUTF("甲");
                peer.out.writeInt(20);
                peer.out.writeLong(123456789);
                peer.out.flush();
                check(peer.in.readUTF().equals("OK"), "retry acknowledged");
            }
        }
        // 单机榜应只有一条，正常平局贡献两条对战记录，掉线局不计入榜单。
        for (String mode : new String[]{"SOLO", "DUEL"}) {
            try (Peer peer = new Peer()) {
                peer.out.writeUTF("TOP");
                peer.out.writeUTF(mode);
                peer.out.writeUTF("HARD");
                peer.out.flush();
                int count = peer.in.readInt();
                check(count == (mode.equals("SOLO") ? 1 : 2), "deduplication and separation");
            }
        }
        System.out.println("PASS: seats, start, scores, death, tie, disconnect, retry, separate boards");
    }
}
