package bmstrainingtool;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Difficulty tables, read from the same daily snapshot the web version uses. */
final class Tables {
    private static final String SNAPSHOT_URL = "https://hamaaaachi.github.io/bms-training-tool/tables-snapshot.json";
    private static final Duration MAX_AGE = Duration.ofHours(20);

    record Entry(String table, String level) {
    }

    private final Map<String, List<Entry>> byMd5 = new HashMap<>();
    private final Map<String, List<Entry>> bySha256 = new HashMap<>();

    /** Uses the downloaded snapshot when there is a readable one, else the one shipped in the jar. */
    static Tables load(Path cached) throws IOException {
        if (Files.exists(cached)) {
            try {
                return parse(Files.readString(cached));
            } catch (IOException | RuntimeException e) {
                Log.warn("ignoring broken table snapshot", e);
            }
        }
        try (InputStream in = Tables.class.getResourceAsStream("/tables-snapshot.json")) {
            if (in == null) {
                throw new IOException("tables-snapshot.json is missing from the jar");
            }
            return parse(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    /** Downloads a newer snapshot if the cached one is old. Returns whether it was replaced. */
    static boolean update(Path cached) throws IOException, InterruptedException {
        if (Files.exists(cached)
                && Files.getLastModifiedTime(cached).toInstant().isAfter(Instant.now().minus(MAX_AGE))) {
            return false;
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(SNAPSHOT_URL)).timeout(Duration.ofSeconds(30)).build();
        HttpResponse<String> response = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
                .send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("HTTP " + response.statusCode());
        }
        parse(response.body());
        Path temp = cached.resolveSibling(cached.getFileName() + ".tmp");
        Files.writeString(temp, response.body());
        Files.move(temp, cached, StandardCopyOption.REPLACE_EXISTING);
        return true;
    }

    private static Tables parse(String json) throws IOException {
        Tables tables = new Tables();
        for (JsonValue table : new JsonReader().parse(json).get("tables")) {
            String name = table.getString("name");
            for (JsonValue raw : table.get("entries")) {
                Entry entry = new Entry(name, raw.get("level").asString());
                add(tables.byMd5, raw.getString("md5", ""), entry);
                add(tables.bySha256, raw.getString("sha256", ""), entry);
            }
        }
        if (tables.byMd5.isEmpty()) {
            throw new IOException("the snapshot has no entries");
        }
        return tables;
    }

    private static void add(Map<String, List<Entry>> index, String hash, Entry entry) {
        if (hash != null && !hash.isEmpty()) {
            index.computeIfAbsent(hash, k -> new ArrayList<>(2)).add(entry);
        }
    }

    List<Entry> lookup(String md5, String sha256) {
        List<Entry> entries = byMd5.get(md5);
        return entries != null ? entries : bySha256.getOrDefault(sha256, List.of());
    }
}
