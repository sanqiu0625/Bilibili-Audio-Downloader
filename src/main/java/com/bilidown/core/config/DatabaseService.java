package com.bilidown.core.config;

import com.bilidown.core.model.AudioFormat;
import com.bilidown.core.model.AudioQuality;
import com.bilidown.core.model.DownloadTask;
import com.bilidown.core.model.TaskStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.nio.file.*;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

@Service
public class DatabaseService {

    private static final Logger log = LoggerFactory.getLogger(DatabaseService.class);
    private static final Path DB_DIR  = Paths.get(System.getProperty("user.home"), ".bilidown");
    private static final String DB_URL = "jdbc:sqlite:" + DB_DIR.resolve("bilidown.db");

    private Connection conn;

    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(DB_DIR);
            Class.forName("org.sqlite.JDBC");
            conn = DriverManager.getConnection(DB_URL);
            try (Statement wal = conn.createStatement()) {
                wal.execute("PRAGMA journal_mode=WAL");
            }
            createSchema();
            log.info("SQLite opened: {}", DB_URL);
        } catch (Exception e) {
            log.error("Failed to open SQLite: {}", e.getMessage(), e);
        }
    }

    @PreDestroy
    public void close() {
        try { if (conn != null) conn.close(); } catch (SQLException ignored) {}
    }

    private void createSchema() throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS settings (" +
                       "key TEXT PRIMARY KEY, value TEXT)");
            st.execute("CREATE TABLE IF NOT EXISTS download_tasks (" +
                       "id TEXT PRIMARY KEY, bvid TEXT, cid INTEGER, " +
                       "title TEXT, author TEXT, status TEXT, progress REAL, " +
                       "output_path TEXT, cover_url TEXT, error_message TEXT, " +
                       "audio_format TEXT, audio_quality TEXT, " +
                       "created_at INTEGER DEFAULT (strftime('%s','now')))");
        }
    }

    // ── Settings ──────────────────────────────────────────────────────────────

    public String getSetting(String key, String defaultValue) {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT value FROM settings WHERE key=?")) {
            ps.setString(1, key);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) return rs.getString(1);
        } catch (Exception e) {
            log.warn("getSetting({}) failed: {}", key, e.getMessage());
        }
        return defaultValue;
    }

    public void setSetting(String key, String value) {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT OR REPLACE INTO settings(key,value) VALUES(?,?)")) {
            ps.setString(1, key);
            ps.setString(2, value != null ? value : "");
            ps.executeUpdate();
        } catch (Exception e) {
            log.warn("setSetting({}) failed: {}", key, e.getMessage());
        }
    }

    // ── Tasks ─────────────────────────────────────────────────────────────────

    public List<DownloadTask> loadTasks() {
        List<DownloadTask> list = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(
                "SELECT id,bvid,cid,title,author,status,progress," +
                "output_path,cover_url,error_message,audio_format,audio_quality " +
                "FROM download_tasks ORDER BY created_at ASC")) {
            while (rs.next()) {
                DownloadTask t = new DownloadTask(
                        rs.getString("id"),
                        rs.getString("bvid"),
                        rs.getLong("cid"),
                        rs.getString("title"),
                        rs.getString("author")
                );
                t.setStatus(safeStatus(rs.getString("status")));
                t.setProgress(rs.getDouble("progress"));
                t.setOutputPath(rs.getString("output_path"));
                t.setCoverUrl(rs.getString("cover_url"));
                t.setErrorMessage(rs.getString("error_message"));
                String fmt = rs.getString("audio_format");
                if (fmt != null) t.setAudioFormat(safeEnum(AudioFormat.class, fmt));
                String qty = rs.getString("audio_quality");
                if (qty != null) t.setAudioQuality(safeEnum(AudioQuality.class, qty));
                list.add(t);
            }
        } catch (Exception e) {
            log.warn("loadTasks failed: {}", e.getMessage());
        }
        return list;
    }

    public void upsertTask(DownloadTask t) {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT OR REPLACE INTO download_tasks" +
                "(id,bvid,cid,title,author,status,progress," +
                "output_path,cover_url,error_message,audio_format,audio_quality)" +
                "VALUES(?,?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, t.getId());
            ps.setString(2, t.getBvid());
            ps.setLong(3, t.getCid());
            ps.setString(4, t.getTitle());
            ps.setString(5, t.getAuthor());
            ps.setString(6, t.getStatus().name());
            ps.setDouble(7, t.getProgress());
            ps.setString(8, t.getOutputPath());
            ps.setString(9, t.getCoverUrl());
            ps.setString(10, t.getErrorMessage());
            ps.setString(11, t.getAudioFormat() != null ? t.getAudioFormat().name() : null);
            ps.setString(12, t.getAudioQuality() != null ? t.getAudioQuality().name() : null);
            ps.executeUpdate();
        } catch (Exception e) {
            log.warn("upsertTask failed: {}", e.getMessage());
        }
    }

    public void deleteTask(String taskId) {
        try (PreparedStatement ps = conn.prepareStatement(
                "DELETE FROM download_tasks WHERE id=?")) {
            ps.setString(1, taskId);
            ps.executeUpdate();
        } catch (Exception e) {
            log.warn("deleteTask failed: {}", e.getMessage());
        }
    }

    private TaskStatus safeStatus(String s) {
        try { return TaskStatus.valueOf(s); } catch (Exception e) { return TaskStatus.FAILED; }
    }

    private <T extends Enum<T>> T safeEnum(Class<T> cls, String s) {
        try { return Enum.valueOf(cls, s); } catch (Exception e) { return null; }
    }
}
