package bmstrainingtool;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** Reads beatoraja's databases. Connections are opened read-only. */
final class Library {
    private record Score(int clear, int playCount) {
    }

    record Today(long plays, long notes) {
    }

    private Library() {
    }

    static List<Song> load(Path songDb, Path scoreDb, Tables tables) throws SQLException {
        Map<String, Score> scores = scores(scoreDb);
        List<Song> songs = new ArrayList<>();
        try (Connection connection = open(songDb);
             Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery("SELECT sha256, md5, title, subtitle, artist, path, minbpm, maxbpm,"
                     + " notes FROM song WHERE sha256 IS NOT NULL AND notes > 0 AND mode = 7")) {
            while (row.next()) {
                String sha256 = row.getString(1);
                String md5 = text(row, 2);
                List<Tables.Entry> entries = tables.lookup(md5, sha256);
                if (entries.isEmpty()) {
                    continue;
                }
                Score score = scores.getOrDefault(sha256, new Score(0, 0));
                songs.add(new Song(sha256, md5, text(row, 3), text(row, 4), text(row, 5), text(row, 6), row.getInt(7),
                        row.getInt(8), row.getInt(9), score.clear, score.playCount, entries));
            }
        }
        return songs;
    }

    /** Empty for a new player: beatoraja creates the file with the first score. */
    private static Map<String, Score> scores(Path scoreDb) throws SQLException {
        Map<String, Score> scores = new HashMap<>();
        if (!Files.exists(scoreDb)) {
            return scores;
        }
        try (Connection connection = open(scoreDb);
             Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery("SELECT sha256, clear, playcount FROM score")) {
            while (row.next()) {
                scores.put(row.getString(1), new Score(row.getInt(2), row.getInt(3)));
            }
        }
        return scores;
    }

    /** beatoraja stores running totals per day, so today is the newest total minus the one before today. */
    static Today today(Path scoreDb) throws SQLException {
        if (!Files.exists(scoreDb)) {
            return new Today(0, 0);
        }
        long midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toEpochSecond();
        String totals = "SELECT playcount, epg + lpg + egr + lgr + egd + lgd + ebd + lbd FROM player ";
        try (Connection connection = open(scoreDb); Statement statement = connection.createStatement()) {
            long[] now = totals(statement, totals + "WHERE date >= " + midnight + " ORDER BY date DESC LIMIT 1");
            long[] before = totals(statement, totals + "WHERE date < " + midnight + " ORDER BY date DESC LIMIT 1");
            if (now == null) {
                return new Today(0, 0);
            }
            return before == null ? new Today(now[0], now[1]) : new Today(now[0] - before[0], now[1] - before[1]);
        }
    }

    private static long[] totals(Statement statement, String sql) throws SQLException {
        try (ResultSet row = statement.executeQuery(sql)) {
            return row.next() ? new long[]{row.getLong(1), row.getLong(2)} : null;
        }
    }

    private static Connection open(Path file) throws SQLException {
        Properties properties = new Properties();
        properties.setProperty("open_mode", "1"); // SQLITE_OPEN_READONLY
        properties.setProperty("busy_timeout", "3000");
        return DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath(), properties);
    }

    private static String text(ResultSet row, int column) throws SQLException {
        String value = row.getString(column);
        return value == null ? "" : value;
    }
}
