package edu.hitsz.application;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;

final class Network {
    static final String HOST = "server";
    static final String NAME = "nickname";
    static final String ROOM = "room";

    static SharedPreferences settings(Context context) {
        return context.getSharedPreferences("online", Context.MODE_PRIVATE);
    }

    static String host(Context context) {
        return settings(context).getString(HOST, "10.0.2.2");
    }

    static void connect(Socket socket, String host) throws IOException {
        socket.connect(new InetSocketAddress(host, 8888), 5000);
        socket.setSoTimeout(6000);
        socket.setTcpNoDelay(true);
    }

    record Status(String code, Difficulty level, String phase, String rival, int rivalScore,
                  int rivalHp, int seconds, int myScore, String result) {}

    record Progress(int score, int hp) {}

    interface Listener {
        void update(Status status);
        void failed(String message);
    }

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

        Match(String host, String name, String room, Difficulty level, Listener listener) {
            this.host = host;
            this.name = name;
            this.room = room;
            this.level = level;
            this.listener = listener;
        }

        void ready() { ready = true; }
        void report(int score, int hp) {
            Progress last = progress;
            if (score != last.score() || hp != last.hp()) {
                progress = new Progress(score, Math.max(0, hp));
            }
        }

        @Override
        public void run() {
            try (Socket connection = socket) {
                connect(connection, host);
                DataInputStream in = new DataInputStream(new BufferedInputStream(connection.getInputStream()));
                DataOutputStream out = new DataOutputStream(new BufferedOutputStream(connection.getOutputStream()));
                out.writeUTF(room.isEmpty() ? "CREATE" : "JOIN");
                out.writeUTF(name);
                out.writeUTF(room.isEmpty() ? level.name() : room);
                out.flush();
                String reply = in.readUTF();
                if (!reply.equals("OK")) {
                    listener.failed(reply);
                    return;
                }
                String code = in.readUTF();
                Difficulty agreed = Difficulty.fromName(in.readUTF());
                Status previous = null;
                while (!closed) {
                    Progress frame = progress;
                    out.writeBoolean(ready);
                    out.writeInt(frame.score());
                    out.writeInt(frame.hp());
                    out.flush();
                    Status status = new Status(code, agreed, in.readUTF(), in.readUTF(),
                            in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readUTF());
                    if (!status.equals(previous)) {
                        listener.update(status);
                        previous = status;
                    }
                    if (!status.result().isEmpty()) return;
                    Thread.sleep(180);
                }
            } catch (IOException | IllegalArgumentException error) {
                if (!closed) listener.failed("连接中断，请检查服务器地址和网络");
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            }
        }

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
