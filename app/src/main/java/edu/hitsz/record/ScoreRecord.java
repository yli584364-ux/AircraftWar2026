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

    public ScoreRecord(long id, String playerName, int score, Instant recordTime) {
        this.id = id;
        this.playerName = playerName;
        this.score = score;
        this.recordTime = recordTime;
    }

    public long getId() { return id; }
    public String getPlayerName() { return playerName; }
    public int getScore() { return score; }
    public Instant getRecordTime() { return recordTime; }
    public String getFormattedTime() { return TIME_FORMAT.format(recordTime); }
}
