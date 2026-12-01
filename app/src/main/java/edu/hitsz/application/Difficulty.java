package edu.hitsz.application;

public enum Difficulty {
    EASY("简单", 28, 32, 4, 300),
    NORMAL("普通", 20, 20, 5, 200),
    HARD("困难", 14, 12, 6, 150);

    public final String displayName;
    final int spawnCycle;
    final int shootCycle;
    final int enemyLimit;
    final int bossThreshold;

    Difficulty(String displayName, int spawnCycle, int shootCycle, int enemyLimit,
               int bossThreshold) {
        this.displayName = displayName;
        this.spawnCycle = spawnCycle;
        this.shootCycle = shootCycle;
        this.enemyLimit = enemyLimit;
        this.bossThreshold = bossThreshold;
    }

    public static Difficulty fromName(String value) {
        for (Difficulty difficulty : values()) {
            if (difficulty.name().equals(value)) {
                return difficulty;
            }
        }
        return NORMAL;
    }
}
