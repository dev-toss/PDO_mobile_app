package com.sampark;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;

/** Deletes only photo/audio files older than six months; database rows remain. */
@WebListener
public final class MediaRetentionCleanupListener implements ServletContextListener {
    private static final long INITIAL_DELAY_MINUTES = 5L;
    private static final long RUN_INTERVAL_HOURS = 24L;
    private ScheduledExecutorService executor;

    @Override
    public void contextInitialized(ServletContextEvent event) {
        executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "pdomobile-media-retention");
            thread.setDaemon(true);
            return thread;
        });
        executor.scheduleWithFixedDelay(this::cleanupSafely, INITIAL_DELAY_MINUTES,
                RUN_INTERVAL_HOURS, TimeUnit.HOURS);
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        if (executor != null) executor.shutdownNow();
    }

    private void cleanupSafely() {
        try {
            cleanup();
        } catch (Exception error) {
            Config.log("Media retention cleanup failed: " + Config.getStackTrace(error));
        }
    }

    private void cleanup() throws Exception {
        String configuredPath = Config.Upload_path;
        if (configuredPath == null || configuredPath.trim().isEmpty()) return;
        Path root = Paths.get(configuredPath).toAbsolutePath().normalize();
        if (!Files.isDirectory(root)) return;

        Instant cutoff = ZonedDateTime.now(ZoneId.systemDefault()).minusMonths(6).toInstant();
        Set<String> protectedPaths = recentMediaPaths();
        int deleted = 0;
        try (Connection connection = Config.getConnection()) {
            if (connection == null) throw new SQLException("Database connection unavailable");
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT media_path FROM pdo_ticket_audit "
                    + "WHERE action_at < DATE_SUB(NOW(), INTERVAL 6 MONTH) "
                    + "AND media_path IS NOT NULL AND media_path <> '' "
                    + "AND media_type IN ('PHOTO','VOICE_NOTE','BEFORE','AFTER')");
                 ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    if (deleteRelative(root, rows.getString(1), protectedPaths)) deleted++;
                }
            }
        }

        // Also handles older files that predate audit logging. Their file
        // modification time is used as the upload-time fallback.
        final int[] scannedDeleted = {0};
        Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                try {
                    if (isMedia(file) && attributes.lastModifiedTime().toInstant().isBefore(cutoff)) {
                        String relative = root.relativize(file).toString().replace('\\', '/');
                        if (!protectedPaths.contains(relative) && Files.deleteIfExists(file)) scannedDeleted[0]++;
                    }
                } catch (IOException error) {
                    Config.log("Could not remove expired media " + file + ": " + error.getMessage());
                }
                return FileVisitResult.CONTINUE;
            }
        });
        Config.log("Media retention cleanup removed " + (deleted + scannedDeleted[0]) + " photo/audio files");
    }

    private Set<String> recentMediaPaths() throws SQLException {
        Set<String> paths = new HashSet<String>();
        try (Connection connection = Config.getConnection()) {
            if (connection == null) throw new SQLException("Database connection unavailable");
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT media_path FROM pdo_ticket_audit "
                    + "WHERE action_at >= DATE_SUB(NOW(), INTERVAL 6 MONTH) "
                    + "AND media_path IS NOT NULL AND media_path <> '' "
                    + "AND media_type IN ('PHOTO','VOICE_NOTE','BEFORE','AFTER')");
                 ResultSet rows = statement.executeQuery()) {
                while (rows.next()) paths.add(normalizeRelative(rows.getString(1)));
            }
        }
        return paths;
    }

    private boolean deleteRelative(Path root, String relative, Set<String> protectedPaths) throws IOException {
        String normalized = normalizeRelative(relative);
        if (normalized.isEmpty() || protectedPaths.contains(normalized)) return false;
        Path file = root.resolve(normalized).normalize();
        if (!file.startsWith(root) || !Files.isRegularFile(file)) return false;
        return Files.deleteIfExists(file);
    }

    private String normalizeRelative(String value) {
        return value == null ? "" : value.trim().replace('\\', '/');
    }

    private boolean isMedia(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png")
                || name.endsWith(".webp") || name.endsWith(".m4a") || name.endsWith(".mp4")
                || name.endsWith(".mp3") || name.endsWith(".wav") || name.endsWith(".ogg")
                || name.endsWith(".webm") || name.endsWith(".3gp") || name.endsWith(".aac");
    }
}
