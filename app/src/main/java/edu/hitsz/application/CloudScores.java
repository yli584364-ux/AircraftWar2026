package edu.hitsz.application;

import edu.hitsz.record.ScoreRecord;

import java.io.*;
import java.net.Socket;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

final class CloudScores {
    static void upload(String host, Difficulty level, ScoreRecord record) throws IOException {
        try (Socket socket = new Socket()) {
            Network.connect(socket, host);
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            out.writeUTF("UPLOAD");
            out.writeUTF(record.getUploadKey());
            out.writeUTF(level.name());
            out.writeUTF(record.getPlayerName());
            out.writeInt(record.getScore());
            out.writeLong(record.getRecordTime().toEpochMilli());
            out.flush();
            if (!new DataInputStream(socket.getInputStream()).readUTF().equals("OK")) {
                throw new IOException("Upload failed");
            }
        }
    }

    static List<ScoreRecord> read(String host, Difficulty level, boolean duel) throws IOException {
        try (Socket socket = new Socket()) {
            Network.connect(socket, host);
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            out.writeUTF("TOP");
            out.writeUTF(duel ? "DUEL" : "SOLO");
            out.writeUTF(level.name());
            out.flush();
            DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            int count = in.readInt();
            if (count < 0 || count > 100) throw new IOException("Invalid leaderboard");
            List<ScoreRecord> records = new ArrayList<>();
            for (int row = 0; row < count; row++) {
                records.add(new ScoreRecord(row + 1, in.readUTF(), in.readInt(),
                        Instant.ofEpochMilli(in.readLong()), "", ""));
            }
            return records;
        }
    }
}
