package bmstrainingtool;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

/** Picks charts (port of pickByTheme in categoryEngine.ts and of clearCeiling.ts). */
final class Recommender {
    static final int PICKS = 3;

    record Candidate(Song song, double bpm, Theme category) {
    }

    private static final Set<String> GACHI_TABLES = Set.of("ウーデオシ小学校難易度表", "Gachimijoy");
    private static final Set<String> DELAY_TABLES = Set.of("ディレイjoy", "Delay小学校難易度表");
    private static final double HIGHSPEED_FALLBACK_BPM = 165;
    private static final int FAILED = 1;
    private static final int HARD = 6;
    private static final int FAILED_WALL = 10;
    private static final int HARD_IGNORE = 7;

    private Recommender() {
    }

    /** Reference tables outrank the pattern heuristics. */
    static Theme forcedCategory(Song song) {
        for (Tables.Entry entry : song.tables()) {
            if (GACHI_TABLES.contains(entry.table())) {
                return Theme.GACHI;
            }
        }
        for (Tables.Entry entry : song.tables()) {
            if (DELAY_TABLES.contains(entry.table())) {
                return Theme.DELAY;
            }
        }
        return null;
    }

    /** Candidates must already carry their forced category. */
    static List<Candidate> pick(List<Candidate> candidates, Theme theme, Map<String, Integer> suggested,
                                Set<String> shownToday, Random random) {
        List<Candidate> pool = new ArrayList<>();
        for (Candidate c : candidates) {
            if (theme == Theme.OMAKASE || c.category == theme) {
                pool.add(c);
            }
        }
        pool = withoutShown(pool, shownToday);
        if (theme == Theme.HIGHSPEED && pool.isEmpty()) {
            for (Candidate c : candidates) {
                if (c.bpm >= HIGHSPEED_FALLBACK_BPM) {
                    pool.add(new Candidate(c.song, c.bpm, Theme.HIGHSPEED));
                }
            }
            pool = withoutShown(pool, shownToday);
        }

        // Least suggested first, then the lowest lamp, then the fewest plays; ties are random.
        java.util.Collections.shuffle(pool, random);
        Comparator<Candidate> need = Comparator
                .comparingInt((Candidate c) -> suggested.getOrDefault(c.song.sha256(), 0))
                .thenComparingInt(c -> c.song.clear())
                .thenComparingInt(c -> c.song.playCount());
        if (theme != Theme.OMAKASE) {
            need = Comparator.comparing((Candidate c) -> forcedCategory(c.song) == null).thenComparing(need);
        }
        pool.sort(need);

        List<Candidate> picks = new ArrayList<>();
        Set<String> titles = new HashSet<>();
        for (Candidate c : pool) {
            if (picks.size() < PICKS && titles.add(c.song.title())) {
                picks.add(c);
            }
        }
        return picks;
    }

    /**
     * A chart for one freed slot. The titles still on screen are never repeated; the chart just played comes back
     * only when there is nothing else. Null when the level has no other chart for the theme.
     */
    static Candidate replacement(List<Candidate> candidates, Theme theme, Set<String> titlesOnScreen,
                                 String playedSha256, Map<String, Integer> suggested, Set<String> shownToday,
                                 Random random) {
        List<Candidate> others = new ArrayList<>(candidates);
        others.removeIf(c -> titlesOnScreen.contains(c.song.title()));
        List<Candidate> unplayed = new ArrayList<>(others);
        unplayed.removeIf(c -> c.song.sha256().equals(playedSha256));
        List<Candidate> picks = pick(unplayed, theme, suggested, shownToday, random);
        if (picks.isEmpty()) {
            picks = pick(others, theme, suggested, shownToday, random);
        }
        return picks.isEmpty() ? null : picks.get(0);
    }

    /** Once everything has been shown today, start over instead of showing nothing. */
    private static List<Candidate> withoutShown(List<Candidate> pool, Set<String> shownToday) {
        List<Candidate> fresh = new ArrayList<>();
        for (Candidate c : pool) {
            if (!shownToday.contains(c.song.title())) {
                fresh.add(c);
            }
        }
        return fresh.isEmpty() ? pool : fresh;
    }

    /** The lowest level where the player mostly fails, or null when there is no such wall yet. */
    static Integer ceiling(List<Song> songs, Track track) {
        TreeMap<Integer, int[]> counts = new TreeMap<>();
        for (Song song : songs) {
            Integer level = song.playCount() > 0 ? track.levelOf(song.tables()) : null;
            if (level == null) {
                continue;
            }
            int[] count = counts.computeIfAbsent(level, k -> new int[2]);
            if (song.clear() == FAILED) {
                count[0]++;
            } else if (song.clear() >= HARD) {
                count[1]++;
            }
        }
        for (Map.Entry<Integer, int[]> e : counts.entrySet()) {
            if (e.getValue()[0] >= FAILED_WALL && e.getValue()[1] < HARD_IGNORE) {
                return e.getKey();
            }
        }
        return null;
    }

    /** The level at which climbing stops: one below the ceiling. */
    static int lastLevel(Track track, Integer ceiling) {
        return ceiling == null ? track.max : ceiling - 1;
    }

    /** The level after climbing by amount. A level already past the last one stays as it is. */
    static int nextLevel(Track track, int level, Integer ceiling, int amount) {
        int last = lastLevel(track, ceiling);
        return level >= last ? level : track.clamp(Math.min(level + amount, last));
    }
}
