package edu.hitsz.dao;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import edu.hitsz.application.Difficulty;
import edu.hitsz.record.ScoreRecord;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class SQLiteRecordDao extends SQLiteOpenHelper implements RecordDao {
    private static final String TABLE = "scores";

    public SQLiteRecordDao(Context context) {
        super(context.getApplicationContext(), "aircraftwar.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE scores (_id INTEGER PRIMARY KEY, difficulty TEXT NOT NULL, "
                + "name TEXT NOT NULL, score INTEGER NOT NULL CHECK(score >= 0), "
                + "played_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX scores_by_rank ON scores (difficulty, score DESC, played_at DESC)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Missing database migration from " + oldVersion
                + " to " + newVersion);
    }

    @Override
    public List<ScoreRecord> getAllRecords(Difficulty difficulty) {
        List<ScoreRecord> records = new ArrayList<>();
        try (Cursor rows = getReadableDatabase().query(TABLE,
                new String[]{"_id", "name", "score", "played_at"}, "difficulty = ?",
                new String[]{difficulty.name()}, null, null, "score DESC, played_at DESC, _id DESC")) {
            while (rows.moveToNext()) {
                records.add(new ScoreRecord(rows.getLong(0), rows.getString(1), rows.getInt(2),
                        Instant.ofEpochMilli(rows.getLong(3))));
            }
        }
        return records;
    }

    @Override
    public void addRecord(Difficulty difficulty, ScoreRecord record) {
        ContentValues row = new ContentValues();
        row.put("difficulty", difficulty.name());
        row.put("name", record.getPlayerName());
        row.put("score", record.getScore());
        row.put("played_at", record.getRecordTime().toEpochMilli());
        getWritableDatabase().insertOrThrow(TABLE, null, row);
    }

    @Override
    public void deleteRecord(long id) {
        getWritableDatabase().delete(TABLE, "_id = ?", new String[]{Long.toString(id)});
    }
}
