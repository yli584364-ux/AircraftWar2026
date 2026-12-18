package edu.hitsz.application;

import edu.hitsz.record.ScoreRecord;

import java.io.*;
import java.net.Socket;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Android 端的在线榜单读写接口。每次请求单独建立 TCP 连接，结束时自动关闭。
 * 两个方法都要等待网络响应，由 ScoreBoardActivity 的后台执行器调用。
 */
final class CloudScores {
    /**
     * 把一条已保存在本机的单机成绩上传到指定服务器，收到 OK 后才正常返回。
     * @param host 服务器地址，端口由 Network.connect 配置。
     * @param level 产生这条成绩时的游戏难度。
     * @param record 包含昵称、得分、时间和稳定上传标识的本地记录。
     * @throws IOException 建连、传输失败或服务端未确认成功时抛出，调用者可以保留原记录重试。
     */
    static void upload(String host, Difficulty level, ScoreRecord record) throws IOException {
        try (Socket socket = new Socket()) {
            Network.connect(socket, host);
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            // 写入顺序与 GameServer.serve 的 UPLOAD 分支对应，接收端逐字段读取。
            out.writeUTF("UPLOAD");
            // 重试从同一条数据库记录取出原标识，让服务端识别重复请求。
            out.writeUTF(record.getUploadKey());
            out.writeUTF(level.name());
            out.writeUTF(record.getPlayerName());
            out.writeInt(record.getScore());
            out.writeLong(record.getRecordTime().toEpochMilli());
            // 先把缓冲区中的完整请求发出去，再等待对端确认，避免双方互相等待。
            out.flush();
            if (!new DataInputStream(socket.getInputStream()).readUTF().equals("OK")) {
                throw new IOException("Upload failed");
            }
        }
    }

    /**
     * 按模式和难度查询在线榜单，沿用服务端给出的名次顺序。
     * @param host 本次查询使用的服务器地址。
     * @param level 要查看的难度。
     * @param duel 为 true 时查对战结果，为 false 时查玩家上传的单机成绩。
     * @return 可直接交给 ScoreAdapter 的记录列表，空榜返回空列表。
     * @throws IOException 网络读写失败或响应条数超出协议范围时抛出。
     */
    static List<ScoreRecord> read(String host, Difficulty level, boolean duel) throws IOException {
        try (Socket socket = new Socket()) {
            Network.connect(socket, host);
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            out.writeUTF("TOP");
            out.writeUTF(duel ? "DUEL" : "SOLO");
            out.writeUTF(level.name());
            out.flush();
            DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            // 服务端先写总条数，客户端据此确定需要连续读取多少组昵称、分数和时间。
            int count = in.readInt();
            if (count < 0 || count > 100) throw new IOException("Invalid leaderboard");
            List<ScoreRecord> records = new ArrayList<>();
            for (int row = 0; row < count; row++) {
                // 在线记录使用显示序号作为行 ID。空上传键让适配器隐藏本机专用的上传和删除按钮。
                records.add(new ScoreRecord(row + 1, in.readUTF(), in.readInt(),
                        Instant.ofEpochMilli(in.readLong()), "", ""));
            }
            return records;
        }
    }
}
