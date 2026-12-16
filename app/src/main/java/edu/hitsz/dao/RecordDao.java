package edu.hitsz.dao;

import edu.hitsz.application.Difficulty;
import edu.hitsz.record.ScoreRecord;

import java.util.List;

public interface RecordDao extends AutoCloseable {
    List<ScoreRecord> getAllRecords(Difficulty difficulty);
    void addRecord(Difficulty difficulty, ScoreRecord record);
    void deleteRecord(long id);
    void markUploaded(String uploadKey, String host);
    @Override void close();
}
