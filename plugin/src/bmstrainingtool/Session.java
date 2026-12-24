package bmstrainingtool;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The practice session. Every change runs on one worker thread and ends by publishing an immutable
 * {@link View}, so the game's render thread never waits for a database or a chart file.
 */
final class Session {
    /** @param picks empty, or one entry per slot with null for a slot that could not be filled */
    record View(Track track, int level, Integer detectedCeiling, Integer manualCeiling, Pace pace, int progress,
                Theme theme, List<Recommender.Candidate> picks, String message, Library.Today today) {
        Integer ceiling() {
            return manualCeiling != null ? manualCeiling : detectedCeiling;
        }
    }

    private interface Task {
        void run() throws Exception;
    }

    private static final class Batch {
        final Recommender.Candidate[] slots = new Recommender.Candidate[Recommender.PICKS];
        final Set<String> recorded = new HashSet<>();

        Batch(List<Recommender.Candidate> picks) {
            picks.toArray(slots);
        }

        int slotOf(String sha256) {
            for (int i = 0; i < slots.length; i++) {
                if (slots[i] != null && slots[i].song().sha256().equals(sha256)) {
                    return i;
                }
            }
            return -1;
        }

        boolean isEmpty() {
            return Arrays.stream(slots).allMatch(Objects::isNull);
        }
    }

    private static final int MAX_ANALYZED = 400;

    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "bms-training-tool");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });
    private final Random random = new Random();
    private final Path directory;
    private final Path songDb;
    private final Path scoreDb;
    private final String playerId;

    private Store store;
    private Tables tables;
    private List<Song> songs = List.of();
    private Library.Today today = new Library.Today(0, 0);
    private Track track = Track.KEYS;
    private Theme theme = Theme.OMAKASE;
    private int level;
    private Integer ceiling;
    private List<Recommender.Candidate> candidates = List.of();
    private final Map<Theme, Batch> batches = new EnumMap<>(Theme.class);

    private volatile View view = new View(Track.KEYS, 0, null, null, new Pace(1, 1), 0, Theme.OMAKASE, List.of(),
            "読み込み中…", new Library.Today(0, 0));

    Session(Path directory, Path songDb, Path scoreDb, String playerId) {
        this.directory = directory;
        this.songDb = songDb;
        this.scoreDb = scoreDb;
        this.playerId = playerId;
    }

    View view() {
        return view;
    }

    void start() {
        Path snapshot = directory.resolve("tables-snapshot.json");
        submit(() -> {
            store = new Store(directory, playerId);
            tables = Tables.load(snapshot);
            track = parse(Track.class, store.state.track, Track.KEYS);
            theme = parse(Theme.class, store.state.theme, Theme.OMAKASE);
            level = savedLevel();
            reloadSongs();
            openLevel();
        });
        Thread updater = new Thread(() -> {
            try {
                if (Tables.update(snapshot)) {
                    submit(() -> {
                        tables = Tables.load(snapshot);
                        reloadSongs();
                        // Charts already on screen stay; the new tables are used from the next draw on.
                        batches.values().removeIf(Batch::isEmpty);
                        loadLevel();
                        publish();
                    });
                }
            } catch (IOException | RuntimeException e) {
                Log.info("difficulty tables were not updated: " + e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "bms-training-tool-tables");
        updater.setDaemon(true);
        updater.start();
    }

    void moveTheme(int step) {
        submit(() -> {
            List<Theme> themes = track.themes();
            showTheme(themes.get(Math.floorMod(themes.indexOf(theme) + step, themes.size())));
        });
    }

    void setTheme(Theme next) {
        submit(() -> {
            if (track.themes().contains(next)) {
                showTheme(next);
            }
        });
    }

    void moveLevel(int step) {
        submit(() -> {
            int next = track.clamp(level + step);
            if (next != level) {
                level = next;
                openLevel();
            }
        });
    }

    void nextTrack() {
        submit(() -> {
            track = Track.values()[(track.ordinal() + 1) % Track.values().length];
            level = savedLevel();
            openLevel();
        });
    }

    void reroll() {
        submit(() -> {
            record();
            batches.remove(theme);
            publish();
        });
    }

    /** Counts the picks as suggested once the player has had time to see them. */
    void markSeen(View seen) {
        submit(() -> {
            if (seen == view) {
                record();
                save();
            }
        });
    }

    void moveCeiling(int step) {
        submit(() -> {
            Integer manual = store.manualCeiling(track);
            int from = manual != null ? manual : ceiling != null ? ceiling : level;
            store.setManualCeiling(track, track.clamp(from + step));
            publish();
            save();
        });
    }

    void detectCeiling() {
        submit(() -> {
            store.setManualCeiling(track, null);
            publish();
            save();
        });
    }

    void movePace(int step) {
        submit(() -> {
            store.setPace(store.pace().move(step));
            publish();
            save();
        });
    }

    /**
     * A play reached the result screen. When it was one of the picks, the level may climb: then all three are drawn
     * again from the new level, otherwise only that slot gets a new chart. Charts chosen elsewhere just update the
     * lamps.
     */
    void songFinished(String sha256) {
        submit(() -> {
            record();
            reloadSongs();
            Batch current = batches.get(theme);
            int slot = current == null ? -1 : current.slotOf(sha256);
            int previous = level;
            if (slot >= 0) {
                climb();
            }
            loadLevel();
            if (level != previous) {
                batches.clear();
            } else {
                batches.entrySet().removeIf(entry -> entry.getKey() != theme && entry.getValue().slotOf(sha256) >= 0);
                if (slot >= 0) {
                    current.slots[slot] = null;
                    fill(current, sha256);
                }
            }
            publish();
            save();
        });
    }

    private void climb() {
        Pace pace = store.pace();
        int progress = store.state.progress.getOrDefault(track.name(), 0) + 1;
        if (progress >= pace.songs()) {
            progress = 0;
            Integer manual = store.manualCeiling(track);
            level = Recommender.nextLevel(track, level,
                    manual != null ? manual : Recommender.ceiling(songs, track), pace.amount());
        }
        store.state.progress.put(track.name(), progress);
    }

    private void fill(Batch batch, String playedSha256) {
        Set<String> onScreen = new HashSet<>();
        for (Recommender.Candidate pick : batch.slots) {
            if (pick != null) {
                onScreen.add(pick.song().title());
            }
        }
        for (int i = 0; i < batch.slots.length; i++) {
            if (batch.slots[i] == null) {
                batch.slots[i] = Recommender.replacement(candidates, theme, onScreen, playedSha256,
                        store.state.suggested, store.shownToday(), random);
                if (batch.slots[i] != null) {
                    onScreen.add(batch.slots[i].song().title());
                }
            }
        }
    }

    private void showTheme(Theme next) {
        theme = next;
        publish();
        save();
    }

    private int savedLevel() {
        return track.clamp(store.state.levels.getOrDefault(track.name(), track.min));
    }

    private void reloadSongs() throws Exception {
        songs = Library.load(songDb, scoreDb, tables);
        today = Library.today(scoreDb);
    }

    private void openLevel() {
        if (!track.themes().contains(theme)) {
            theme = Theme.OMAKASE;
        }
        batches.clear();
        loadLevel();
        publish();
        save();
    }

    /** Prepares every theme of the current track and level at once, so changing theme is instant. */
    private void loadLevel() {
        ceiling = Recommender.ceiling(songs, track);

        List<Song> atLevel = new ArrayList<>();
        for (Song song : songs) {
            Integer songLevel = track.levelOf(song.tables());
            if (songLevel != null && songLevel == level) {
                atLevel.add(song);
            }
        }
        if (atLevel.size() > MAX_ANALYZED) {
            Collections.shuffle(atLevel, random);
            atLevel = atLevel.subList(0, MAX_ANALYZED);
        }
        candidates = analyze(atLevel);
    }

    private List<Recommender.Candidate> analyze(List<Song> list) {
        long announceAt = System.nanoTime() + 200_000_000L;
        List<Recommender.Candidate> result = new ArrayList<>();
        boolean analyzed = false;
        for (Song song : list) {
            Path file;
            try {
                file = Path.of(song.path());
            } catch (InvalidPathException e) {
                continue;
            }
            if (!Files.exists(file)) {
                continue;
            }
            ChartAnalyzer.Result chart = store.analysis.get(song.sha256());
            if (chart == null) {
                try {
                    chart = ChartAnalyzer.analyze(Files.readAllBytes(file));
                } catch (IOException | RuntimeException e) {
                    Log.info("skipping unreadable chart " + file + ": " + e);
                    continue;
                }
                store.analysis.put(song.sha256(), chart);
                analyzed = true;
                if (System.nanoTime() > announceAt) {
                    announceAt = Long.MAX_VALUE;
                    show(List.of(), "譜面を解析中…（初回のみ）");
                }
            }
            Theme forced = Recommender.forcedCategory(song);
            result.add(new Recommender.Candidate(song, chart.bpm(), forced == null ? chart.category() : forced));
        }
        if (analyzed) {
            store.saveAnalysis();
        }
        return result;
    }

    private void record() {
        Batch batch = batches.get(theme);
        if (batch == null) {
            return;
        }
        for (Recommender.Candidate pick : batch.slots) {
            if (pick != null && batch.recorded.add(pick.song().sha256())) {
                store.recordShown(pick);
            }
        }
    }

    private void publish() {
        Batch batch = batches.computeIfAbsent(theme, key -> {
            Batch drawn = new Batch(
                    Recommender.pick(candidates, key, store.state.suggested, store.shownToday(), random));
            // With too few charts left that were not shown today, repeat some instead of leaving a slot empty.
            fill(drawn, null);
            return drawn;
        });
        String message = null;
        if (songs.isEmpty()) {
            message = "難易度表に載っている7鍵の曲が見つかりません";
        } else if (batch.isEmpty()) {
            message = track.format(level) + " にこのテーマの曲がありません";
        }
        show(message != null ? List.of() : Collections.unmodifiableList(Arrays.asList(batch.slots.clone())), message);
    }

    private void show(List<Recommender.Candidate> picks, String message) {
        boolean ready = store != null;
        view = new View(track, level, ceiling, ready ? store.manualCeiling(track) : null,
                ready ? store.pace() : new Pace(1, 1),
                ready ? store.state.progress.getOrDefault(track.name(), 0) : 0, theme, picks, message, today);
    }

    private void save() {
        store.state.track = track.name();
        store.state.theme = theme.name();
        store.state.levels.put(track.name(), level);
        store.saveState();
    }

    private void submit(Task task) {
        worker.execute(() -> {
            try {
                task.run();
            } catch (Exception e) {
                Log.warn("session task failed", e);
                show(List.of(), "エラーが発生しました（ログを確認してください）");
            }
        });
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String name, E fallback) {
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException | NullPointerException e) {
            return fallback;
        }
    }
}
