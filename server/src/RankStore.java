import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * 服务器的成绩存储。进程启动时从二进制文件加载，运行时按唯一键在内存中维护记录。
 * 查询与保存共用实例锁，避免读取到一次批量更新的中间状态。
 */
final class RankStore {
    /** 一条上榜记录。key 标识这一条成绩，mode 区分单机与对战，time 为毫秒时间戳。 */
    record Entry(String key, String mode, String difficulty, String name, int score, long time) {
        /** 按固定顺序将记录写入数据流。增减字段时，加载文件的读取顺序也要同步调整。 */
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

    /**
     * 打开指定的榜单文件并重建内存索引。首次运行时文件尚未创建，内存榜单为空。
     * @param file 服务端保存全部成绩的路径。
     * @throws IOException 文件无法读取、记录数非法或内容不完整时抛出。
     */
    RankStore(Path file) throws IOException {
        this.file = file.toAbsolutePath();
        if (Files.exists(file)) {
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
                // 文件头保存记录数。随后每次循环读取一条与 Entry.write 格式相同的记录。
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

    /**
     * 一次保存一条单机成绩，或同一局对战的两条成绩。
     * 相同键和内容的重试直接成功；同一键对应不同内容时拒绝整批写入。
     * @param entries 本次需要一起持久化的成绩。
     * @throws IOException 标识冲突、写入失败或文件系统无法原子替换文件时抛出。
     */
    synchronized void save(Entry... entries) throws IOException {
        // 先在副本中验证整批记录。任一条冲突时，内存中的正式榜单仍对应原文件。
        Map<String, Entry> updated = new LinkedHashMap<>(scores);
        for (Entry entry : entries) {
            Entry previous = updated.putIfAbsent(entry.key(), entry);
            if (previous != null && !entry.equals(previous)) {
                throw new IOException("Conflicting score ID");
            }
        }
        // 没有新增键，说明这批记录之前已经保存，可以省去一次文件重写。
        if (updated.size() == scores.size()) return;
        // 临时文件放在目标文件的同一目录，便于在同一文件系统内完成原子替换。
        Path temp = Files.createTempFile(file.getParent(), "ranks-", ".tmp");
        try {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temp)))) {
                out.writeInt(updated.size());
                for (Entry entry : updated.values()) entry.write(out);
            }
            // 输出流关闭后才替换正式文件；替换成功后才把新记录发布给后续查询。
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            scores.putAll(updated);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /**
     * 取出指定模式和难度的前 100 条成绩。
     * 先按分数从高到低排列，同分时较新的记录在前，时间也相同时按唯一键固定顺序。
     * @param mode SOLO 为单机上传，DUEL 为正常结算的双人对战。
     * @param difficulty 与游戏难度枚举名一致的筛选值。
     * @return 已按名次排列的记录，无匹配项时返回空列表。
     */
    synchronized List<Entry> top(String mode, String difficulty) {
        return scores.values().stream()
                .filter(row -> row.mode().equals(mode) && row.difficulty().equals(difficulty))
                .sorted(Comparator.comparingInt(Entry::score).reversed()
                        .thenComparing(Comparator.comparingLong(Entry::time).reversed())
                        .thenComparing(Entry::key))
                .limit(100).toList();
    }
}
