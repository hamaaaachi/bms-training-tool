package bmstrainingtool;

import com.badlogic.gdx.utils.Json;
import com.badlogic.gdx.utils.JsonWriter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The tool's own files. Used from the session's worker thread only. */
final class Store {
    /** Field names are the JSON format. */
    static final class State {
        String track = Track.KEYS.name();
        String theme = Theme.OMAKASE.name();
        HashMap<String, Integer> levels = new HashMap<>();
        HashMap<String, Integer> suggested = new HashMap<>();
        HashMap<String, Integer> progress = new HashMap<>();
        HashMap<String, Integer> ceilings = new HashMap<>();
        String ceilingDate = "";
        int paceSongs = 1;
        int paceAmount = 1;
        String shownDate = "";
        ArrayList<String> shownTitles = new ArrayList<>();
    }

    private final Path stateFile;
    private final Path analysisFile;
    final State state;
    final Map<String, ChartAnalyzer.Result> analysis = new HashMap<>();

    Store(Path directory, String playerId) throws IOException {
        Files.createDirectories(directory);
        stateFile = directory.resolve("state-" + playerId + ".json");
        analysisFile = directory.resolve("analysis-v" + ChartAnalyzer.VERSION + ".tsv");
        state = readState();
        readAnalysis();
    }

    private State readState() {
        if (Files.exists(stateFile)) {
            try {
                State read = json().fromJson(State.class, Files.readString(stateFile));
                if (read != null) {
                    return read;
                }
            } catch (IOException | RuntimeException e) {
                Log.warn("starting over, state file is unreadable", e);
            }
        }
        return new State();
    }

    private void readAnalysis() {
        if (!Files.exists(analysisFile)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(analysisFile)) {
                String[] column = line.split("\t");
                analysis.put(column[0],
                        new ChartAnalyzer.Result(Double.parseDouble(column[1]), Theme.valueOf(column[2])));
            }
        } catch (IOException | RuntimeException e) {
            Log.warn("chart analysis cache is unreadable, charts will be analyzed again", e);
        }
    }

    /** The ceiling the player set today, or null to use the detected one. */
    Integer manualCeiling(Track track) {
        return state.ceilingDate.equals(LocalDate.now().toString()) ? state.ceilings.get(track.name()) : null;
    }

    /** @param ceiling null goes back to the detected one */
    void setManualCeiling(Track track, Integer ceiling) {
        String today = LocalDate.now().toString();
        if (!state.ceilingDate.equals(today)) {
            state.ceilingDate = today;
            state.ceilings.clear();
        }
        if (ceiling == null) {
            state.ceilings.remove(track.name());
        } else {
            state.ceilings.put(track.name(), ceiling);
        }
    }

    Pace pace() {
        return new Pace(state.paceSongs, state.paceAmount);
    }

    void setPace(Pace pace) {
        state.paceSongs = pace.songs();
        state.paceAmount = pace.amount();
        state.progress.clear();
    }

    Set<String> shownToday() {
        return state.shownDate.equals(LocalDate.now().toString()) ? new HashSet<>(state.shownTitles) : Set.of();
    }

    void recordShown(Recommender.Candidate pick) {
        String today = LocalDate.now().toString();
        if (!state.shownDate.equals(today)) {
            state.shownDate = today;
            state.shownTitles.clear();
        }
        state.suggested.merge(pick.song().sha256(), 1, Integer::sum);
        state.shownTitles.add(pick.song().title());
    }

    void saveState() {
        write(stateFile, json().toJson(state));
    }

    void saveAnalysis() {
        StringBuilder text = new StringBuilder();
        analysis.forEach((sha256, result) -> text.append(sha256).append('\t').append(result.bpm()).append('\t')
                .append(result.category().name()).append('\n'));
        write(analysisFile, text.toString());
    }

    private static Json json() {
        Json json = new Json(JsonWriter.OutputType.json);
        json.setIgnoreUnknownFields(true);
        json.setElementType(State.class, "levels", Integer.class);
        json.setElementType(State.class, "suggested", Integer.class);
        json.setElementType(State.class, "progress", Integer.class);
        json.setElementType(State.class, "ceilings", Integer.class);
        json.setElementType(State.class, "shownTitles", String.class);
        return json;
    }

    private static void write(Path file, String text) {
        try {
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temp, text);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Log.warn("could not save " + file, e);
        }
    }
}
