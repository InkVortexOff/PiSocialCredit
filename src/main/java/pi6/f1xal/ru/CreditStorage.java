package pi6.f1xal.ru;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

 
                                             
  
                                                                       
                                                                         
                                                                     
  
                                                                            
                                                                       
                                                                        
                                                           
                                               
 
public final class CreditStorage {

                                                                 
    private static final long FLUSH_INTERVAL_MILLIS = 5000L;

    private final JavaPlugin plugin;
    private final ConcurrentHashMap<UUID, PlayerData> cache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, UUID> nameIndex = new ConcurrentHashMap<>();
    private final Set<UUID> dirty = ConcurrentHashMap.newKeySet();
    private final ExecutorService writer;

    private Connection connection;
    private volatile long lastFlushAt = System.currentTimeMillis();

    public CreditStorage(JavaPlugin plugin) {
        this.plugin = plugin;
        this.writer = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "PiSC-DB");
            thread.setDaemon(true);
            return thread;
        });

        connect();
        createTable();
        loadAll();
        migrateLegacyYaml();
    }

                                                                     
                                      
                                                                        

    private void connect() {
        try {
            Class.forName("org.sqlite.JDBC");

            File folder = plugin.getDataFolder();
            if (!folder.exists() && !folder.mkdirs()) {
                plugin.getLogger().warning("Не удалось создать папку плагина: " + folder);
            }

            File db = new File(folder, "players.db");
            connection = DriverManager.getConnection("jdbc:sqlite:" + db.getPath());

            try (Statement st = connection.createStatement()) {
                
                
                st.execute("PRAGMA journal_mode=WAL");
                st.execute("PRAGMA synchronous=NORMAL");
                st.execute("PRAGMA busy_timeout=5000");
            }

            plugin.getLogger().info("SQLite-хранилище подключено: " + db.getName());
        } catch (Exception ex) {
            connection = null;
            plugin.getLogger().severe("Не удалось подключить SQLite: " + ex.getMessage());
        }
    }

    private void createTable() {
        if (connection == null) {
            return;
        }
        try (Statement st = connection.createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS players ("
                    + "uuid TEXT PRIMARY KEY, "
                    + "name TEXT, "
                    + "credit INTEGER NOT NULL DEFAULT 0)");
        } catch (SQLException ex) {
            plugin.getLogger().severe("Не удалось создать таблицу players: " + ex.getMessage());
        }
    }

    private void loadAll() {
        if (connection == null) {
            return;
        }
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT uuid, name, credit FROM players")) {
            while (rs.next()) {
                UUID uuid = parseUuid(rs.getString("uuid"));
                if (uuid != null) {
                    PlayerData data = new PlayerData(rs.getString("name"), rs.getInt("credit"));
                    cache.put(uuid, data);
                    indexName(uuid, data.name());
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().severe("Не удалось прочитать кредиты из SQLite: " + ex.getMessage());
        }
    }

     
                                                                       
                                                                      
     
    private void migrateLegacyYaml() {
        File legacy = new File(plugin.getDataFolder(), "players.yml");
        if (!legacy.isFile()) {
            return;
        }

        YamlConfiguration data = YamlConfiguration.loadConfiguration(legacy);
        ConfigurationSection section = data.getConfigurationSection("players");
        int migrated = 0;
        int skipped = 0;

        if (section != null) {
            for (String key : section.getKeys(false)) {
                UUID uuid = parseUuid(key);
                if (uuid == null) {
                    continue;
                }
                if (cache.containsKey(uuid)) {
                    skipped++;
                    continue;
                }
                PlayerData value = new PlayerData(
                        section.getString(key + ".name"),
                        section.getInt(key + ".credit", 0));
                cache.put(uuid, value);
                indexName(uuid, value.name());
                dirty.add(uuid);
                migrated++;
            }
        }
        flushDirty(true);

        File renamed = new File(plugin.getDataFolder(), "players.yml.migrated");
        try {
            Files.move(legacy.toPath(), renamed.toPath(), StandardCopyOption.REPLACE_EXISTING);
            plugin.getLogger().info("Миграция players.yml в SQLite: перенесено " + migrated
                    + ", пропущено (уже в базе) " + skipped + ". Старый файл: " + renamed.getName());
        } catch (IOException ex) {
            plugin.getLogger().warning("Данные перенесены в SQLite, но players.yml не переименован: "
                    + ex.getMessage());
        }
    }

     
                                                                     
                                                       
     
    private void persist(UUID uuid, PlayerData data) {
        if (writer.isShutdown()) {
            return;
        }
        dirty.add(uuid);

        long now = System.currentTimeMillis();
        if (now - lastFlushAt < FLUSH_INTERVAL_MILLIS) {
            return;
        }
        lastFlushAt = now;
        scheduleFlush(false);
    }

                                                     
    private void scheduleFlush(boolean waitForResult) {
        if (writer.isShutdown()) {
            return;
        }
        Set<UUID> batch = Set.copyOf(dirty);
        dirty.removeAll(batch);
        if (batch.isEmpty()) {
            return;
        }

        flushDirty(waitForResult);
    }

                                                     
    private void flushDirty(boolean waitForResult) {
        if (writer.isShutdown()) {
            return;
        }
        Set<UUID> batch = Set.copyOf(dirty);
        dirty.removeAll(batch);
        if (batch.isEmpty()) {
            return;
        }
        writer.execute(() -> writeBatch(batch));
    }

    private void writeBatch(Set<UUID> uuids) {
        if (connection == null) {
            return;
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO players(uuid, name, credit) VALUES(?, ?, ?) "
                        + "ON CONFLICT(uuid) DO UPDATE SET name = excluded.name, credit = excluded.credit")) {
            for (UUID uuid : uuids) {
                PlayerData data = cache.get(uuid);
                if (data == null) {
                    continue;
                }
                ps.setString(1, uuid.toString());
                ps.setString(2, data.name());
                ps.setInt(3, data.credit());
                ps.addBatch();
            }
            ps.executeBatch();
        } catch (SQLException ex) {
            plugin.getLogger().severe("Не удалось сохранить кредиты (" + uuids.size()
                    + " записей): " + ex.getMessage());
            
            dirty.addAll(uuids);
        }
    }

                                                                               
    public void flush() {
        scheduleFlush(true);
    }

                                       
    public boolean hasPendingWrites() {
        return !dirty.isEmpty();
    }

     
                                                                
                               
     
    public void save() {
        if (!writer.isShutdown()) {
            scheduleFlush(true);
            try {
                
                writer.submit(() -> { }).get(10, TimeUnit.SECONDS);
            } catch (Exception ex) {
                plugin.getLogger().warning("Не удалось дождаться записи очереди SQLite: " + ex.getMessage());
            }
            writer.shutdown();
        }
        try {
            writer.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        if (connection != null) {
            try {
                connection.close();
                connection = null;
            } catch (SQLException ex) {
                plugin.getLogger().warning("Не удалось закрыть соединение SQLite: " + ex.getMessage());
            }
        }
    }

                                                                     
                                           
                                                                        

    public int getCredit(UUID uuid) {
        PlayerData data = cache.get(uuid);
        return data == null ? 0 : data.credit();
    }

    public String getName(UUID uuid) {
        PlayerData data = cache.get(uuid);
        return data == null ? null : data.name();
    }

    public void ensure(UUID uuid, String name) {
        PlayerData existing = cache.get(uuid);
        if (existing != null && existing.name() != null && existing.name().equals(name)) {
            return;
        }
        PlayerData updated = cache.compute(uuid, (key, current) ->
                current == null ? new PlayerData(name, 0) : new PlayerData(name, current.credit()));
        indexName(uuid, updated.name());
        persist(uuid, updated);
    }

    public void setCredit(UUID uuid, String name, int credit) {
        PlayerData updated = cache.compute(uuid, (key, existing) -> {
            String finalName = name != null ? name : (existing == null ? null : existing.name());
            return new PlayerData(finalName, credit);
        });
        indexName(uuid, updated.name());
        persist(uuid, updated);
    }

    public void addCredit(UUID uuid, String name, int amount) {
        PlayerData updated = cache.compute(uuid, (key, existing) -> {
            int current = existing == null ? 0 : existing.credit();
            
            long sum = (long) current + amount;
            int credit = (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, sum));
            String finalName = name != null ? name : (existing == null ? null : existing.name());
            return new PlayerData(finalName, credit);
        });
        indexName(uuid, updated.name());
        persist(uuid, updated);
    }

                                                          
    public UUID findByName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        return nameIndex.get(name.trim().toLowerCase(Locale.ROOT));
    }

    public List<String> names() {
        List<String> list = new ArrayList<>();
        for (PlayerData data : cache.values()) {
            if (data.name() != null) {
                list.add(data.name());
            }
        }
        return list;
    }

    public List<CreditEntry> topPositive(int limit) {
        PriorityQueue<CreditEntry> queue =
                new PriorityQueue<>(Comparator.comparingInt(CreditEntry::credit));
        for (Map.Entry<UUID, PlayerData> entry : cache.entrySet()) {
            PlayerData data = entry.getValue();
            if (data.credit() <= 0) {
                continue;
            }
            queue.offer(new CreditEntry(entry.getKey(), displayName(entry), data.credit()));
            if (queue.size() > limit) {
                queue.poll();
            }
        }
        List<CreditEntry> list = new ArrayList<>(queue);
        list.sort(Comparator.comparingInt(CreditEntry::credit).reversed());
        return list;
    }

    public List<CreditEntry> topNegative(int limit) {
        PriorityQueue<CreditEntry> queue =
                new PriorityQueue<>(Comparator.comparingInt(CreditEntry::credit).reversed());
        for (Map.Entry<UUID, PlayerData> entry : cache.entrySet()) {
            PlayerData data = entry.getValue();
            if (data.credit() >= 0) {
                continue;
            }
            queue.offer(new CreditEntry(entry.getKey(), displayName(entry), data.credit()));
            if (queue.size() > limit) {
                queue.poll();
            }
        }
        List<CreditEntry> list = new ArrayList<>(queue);
        list.sort(Comparator.comparingInt(CreditEntry::credit));
        return list;
    }

    private static String displayName(Map.Entry<UUID, PlayerData> entry) {
        String name = entry.getValue().name();
        return name != null ? name : entry.getKey().toString().substring(0, 8);
    }

    private void indexName(UUID uuid, String name) {
        if (name == null || name.isBlank()) {
            return;
        }
        nameIndex.put(name.trim().toLowerCase(Locale.ROOT), uuid);
    }

    private static UUID parseUuid(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(input.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

                                   
    public record PlayerData(String name, int credit) {
    }

                                 
    public record CreditEntry(UUID uuid, String name, int credit) {
    }
}
