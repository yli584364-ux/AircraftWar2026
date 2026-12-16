import java.io.*;
import java.net.*;
import java.util.UUID;

/** Run against a fresh disposable GameServer, never the shared score file. */
public final class ProtocolTest {
    private static int port;

    private record Reply(String phase, String rival, int score, int hp, int mine, String result) {}

    private static final class Peer implements AutoCloseable {
        private final Socket socket;
        private final DataInputStream in;
        private final DataOutputStream out;

        Peer() throws IOException {
            socket = new Socket("127.0.0.1", port);
            socket.setSoTimeout(4000);
            in = new DataInputStream(socket.getInputStream());
            out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        }

        String enter(String code) throws IOException {
            out.writeUTF(code == null ? "CREATE" : "JOIN");
            out.writeUTF(code == null ? "甲" : "乙");
            out.writeUTF(code == null ? "HARD" : code);
            out.flush();
            if (!in.readUTF().equals("OK")) return null;
            String number = in.readUTF();
            check(in.readUTF().equals("HARD"), "room difficulty");
            return number;
        }

        Reply send(boolean ready, int score, int hp) throws IOException {
            out.writeBoolean(ready);
            out.writeInt(score);
            out.writeInt(hp);
            out.flush();
            String phase = in.readUTF();
            String rival = in.readUTF();
            int points = in.readInt();
            int life = in.readInt();
            in.readInt();
            return new Reply(phase, rival, points, life, in.readInt(), in.readUTF());
        }

        @Override public void close() throws IOException { socket.close(); }
    }

    private static void check(boolean valid, String what) {
        if (!valid) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        port = Integer.parseInt(args[0]);
        try (Peer a = new Peer(); Peer b = new Peer(); Peer extra = new Peer()) {
            String code = a.enter(null);
            check(a.send(true, 0, 1500).phase.equals("WAIT"), "waiting room");
            check(code.equals(b.enter(code)), "join");
            check(extra.enter(code) == null, "third player rejected");
            check(b.send(true, 0, 1500).phase.equals("PLAY"), "guest starts");
            check(a.send(true, 0, 1500).phase.equals("PLAY"), "host starts");
            a.send(true, 40, 0);
            Reply view = b.send(true, 20, 500);
            check(view.hp == 0 && view.score == 40 && view.result.isEmpty(), "keep playing");
            check(b.send(true, 40, 0).result.contains("平局"), "guest tie");
            Reply end = a.send(true, 50, 10);
            check(end.result.contains("平局") && end.mine == 40, "frozen result");
        }
        try (Peer a = new Peer()) {
            String code = a.enter(null);
            try (Peer b = new Peer()) {
                b.enter(code);
                a.send(true, 0, 1500);
                b.send(true, 0, 1500);
            }
            boolean won = false;
            for (int i = 0; i < 20 && !won; i++) {
                Thread.sleep(50);
                won = a.send(true, 0, 1500).result.contains("对方退出");
            }
            check(won, "disconnect verdict");
        }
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
