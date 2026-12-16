import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Only the server writes this file. One successful replacement commits a whole match. */
final class RankStore {
    record Entry(String key, String mode, String difficulty, String name, int score, long time) {
        void write(DataOutputStream out) throws IOException {
            out.writeUTF(key);
            out.writeUTF(mode);
            out.writeUTF(difficulty);
            out.writeUTF(name);
            out.writeInt(score);
            out.writeLong(time);
        }
    }

    private final Path file;
    private final Map<String, Entry> scores = new LinkedHashMap<>();

    RankStore(Path file) throws IOException {
        this.file = file.toAbsolutePath();
        if (Files.exists(file)) {
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
                int count = in.readInt();
                if (count < 0) throw new IOException("Invalid score count");
                for (int i = 0; i < count; i++) {
                    Entry entry = new Entry(in.readUTF(), in.readUTF(), in.readUTF(),
                            in.readUTF(), in.readInt(), in.readLong());
                    scores.put(entry.key(), entry);
                }
            }
        }
    }

    synchronized void save(Entry... entries) throws IOException {
        Map<String, Entry> updated = new LinkedHashMap<>(scores);
        for (Entry entry : entries) {
            Entry previous = updated.putIfAbsent(entry.key(), entry);
            if (previous != null && !entry.equals(previous)) {
                throw new IOException("Conflicting score ID");
            }
        }
        if (updated.size() == scores.size()) return;
        Path temp = Files.createTempFile(file.getParent(), "ranks-", ".tmp");
        try {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temp)))) {
                out.writeInt(updated.size());
                for (Entry entry : updated.values()) entry.write(out);
            }
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            scores.putAll(updated);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    synchronized List<Entry> top(String mode, String difficulty) {
        return scores.values().stream()
                .filter(row -> row.mode().equals(mode) && row.difficulty().equals(difficulty))
                .sorted(Comparator.comparingInt(Entry::score).reversed()
                        .thenComparing(Comparator.comparingLong(Entry::time).reversed())
                        .thenComparing(Entry::key))
                .limit(100).toList();
    }
}
