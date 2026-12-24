package bmstrainingtool;

import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Prints what the Java port decides for a real library. crosscheck.js compares it with the web version. */
public final class CrossCheck {
    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(args[2], "UTF-8");
        List<Song> songs = Library.load(Path.of(args[0]), Path.of(args[1]), Tables.load(Path.of("no-such-file")));

        List<Recommender.Candidate> candidates = new ArrayList<>();
        Map<String, Integer> suggested = new HashMap<>();
        Set<String> shown = new HashSet<>();
        ChartAnalyzer.Result[] charts = new ChartAnalyzer.Result[songs.size()];
        java.util.stream.IntStream.range(0, songs.size()).parallel().forEach(i -> {
            try {
                Path file = Path.of(songs.get(i).path());
                charts[i] = Files.exists(file) ? ChartAnalyzer.analyze(Files.readAllBytes(file)) : null;
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        for (int i = 0; i < charts.length; i++) {
            if (charts[i] == null) {
                continue;
            }
            Song song = songs.get(i);
            Theme forced = Recommender.forcedCategory(song);
            StringBuilder line = new StringBuilder("chart\t" + song.sha256() + "\t" + (float) charts[i].bpm() + "\t"
                    + charts[i].category().name().toLowerCase() + "\t"
                    + (forced == null ? "-" : forced.name().toLowerCase()));
            for (Track track : Track.values()) {
                Integer level = track.levelOf(song.tables());
                line.append('\t').append(level == null ? "-" : track.format(level));
            }
            out.println(line);
            candidates.add(new Recommender.Candidate(song, charts[i].bpm(), forced == null ? charts[i].category() : forced));
            suggested.put(song.sha256(), Integer.parseInt(song.sha256().substring(0, 2), 16) % 3);
            if (Integer.parseInt(song.sha256().substring(2, 4), 16) % 4 == 0) {
                shown.add(song.title());
            }
        }
        for (Track track : Track.values()) {
            Integer ceiling = Recommender.ceiling(songs, track);
            out.println("ceiling\t" + track.ordinal() + "\t" + ceiling);
            for (int level = track.min; level <= track.max; level++) {
                for (int amount = 1; amount <= 3; amount++) {
                    out.println("next\t" + track.ordinal() + "\t" + level + "\t" + amount + "\t"
                            + Recommender.nextLevel(track, level, ceiling, amount));
                }
                List<Recommender.Candidate> atLevel = new ArrayList<>();
                for (Recommender.Candidate c : candidates) {
                    Integer songLevel = track.levelOf(c.song().tables());
                    if (songLevel != null && songLevel == level) {
                        atLevel.add(c);
                    }
                }
                for (Theme theme : track.themes()) {
                    StringBuilder line = new StringBuilder("pick\t" + track.ordinal() + "\t" + level + "\t"
                            + theme.name().toLowerCase());
                    // Ties are random, so compare what the order is decided by rather than the titles.
                    for (Recommender.Candidate c : Recommender.pick(atLevel, theme, suggested, shown, new Random())) {
                        line.append('\t').append(Recommender.forcedCategory(c.song()) != null).append(',')
                                .append(suggested.get(c.song().sha256())).append(',').append(c.song().clear())
                                .append(',').append(c.song().playCount()).append(',')
                                .append(c.category().name().toLowerCase());
                    }
                    out.println(line);
                }
            }
        }
        out.close();
    }
}
