package edu.hitsz.record;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public final class ScoreRecord {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter
            .ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private final long id;
    private final String playerName;
    private final int score;
    private final Instant recordTime;
    private final String uploadKey;
    private final String uploadedTo;

    public ScoreRecord(long id, String playerName, int score, Instant recordTime) {
        this(id, playerName, score, recordTime, java.util.UUID.randomUUID().toString(), "");
    }

    public ScoreRecord(long id, String playerName, int score, Instant recordTime,
                       String uploadKey, String uploadedTo) {
        this.id = id;
        this.playerName = playerName;
        this.score = score;
        this.recordTime = recordTime;
        this.uploadKey = uploadKey;
        this.uploadedTo = uploadedTo;
    }

    public long getId() { return id; }
    public String getUploadKey() { return uploadKey; }
    public String getUploadedTo() { return uploadedTo; }
    public String getPlayerName() { return playerName; }
    public int getScore() { return score; }
    public Instant getRecordTime() { return recordTime; }
    public String getFormattedTime() { return TIME_FORMAT.format(recordTime); }
}
