package bmstrainingtool;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Classifies a chart by its note patterns (port of web/src/bms and web/src/analysis/category.ts).
 * Unlike the web version, chords at a high BPM do not make a chart GACHI.
 */
final class ChartAnalyzer {
    /** Bump whenever classification changes: cached results of older versions are discarded. */
    static final int VERSION = 2;

    record Result(double bpm, Theme category) {
    }

    private record Note(double beat, String channel, boolean scratch) {
    }

    private record Event(double position, char kind, double value, String channel) {
    }

    private static final double JACK_HEAVY = 0.15;
    private static final double DELAY_TUPLET = 0.4;
    private static final double HIGHSPEED_BPM = 180;
    private static final double JACK_BEATS = 0.26;
    private static final double SAME_BEAT = 0.0001;

    private static final Pattern MEASURE = Pattern.compile("(\\d{3})([0-9A-Za-z]{2}):(.*)");
    private static final Pattern DEFINITION = Pattern.compile("BPM([0-9A-Za-z]{2})", Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBER = Pattern.compile("[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?");
    private static final Pattern NOTE_CHANNEL = Pattern.compile("[1256][1-9]");

    private ChartAnalyzer() {
    }

    static Result analyze(byte[] file) {
        // Only ASCII commands matter here, so the title encoding does not.
        String[] lines = new String(file, StandardCharsets.ISO_8859_1).split("\\r\\n|\\r|\\n");
        Map<String, Double> bpmDefs = new HashMap<>();
        TreeMap<Integer, Map<String, List<String>>> measures = new TreeMap<>();
        double headerBpm = Double.NaN;

        for (String raw : lines) {
            String line = raw.trim();
            if (!line.startsWith("#") || line.length() < 2) {
                continue;
            }
            String body = line.substring(1);
            Matcher measure = MEASURE.matcher(body);
            if (measure.matches()) {
                measures.computeIfAbsent(Integer.valueOf(measure.group(1)), k -> new HashMap<>())
                        .computeIfAbsent(measure.group(2).toUpperCase(), k -> new ArrayList<>())
                        .add(measure.group(3).trim());
                continue;
            }
            String[] parts = body.split("\\s", 2);
            String value = parts.length < 2 ? "" : parts[1].trim();
            Matcher definition = DEFINITION.matcher(parts[0]);
            if (definition.matches()) {
                bpmDefs.put(definition.group(1).toUpperCase(), parseLeadingNumber(value));
            } else if (parts[0].equalsIgnoreCase("BPM")) {
                headerBpm = parseLeadingNumber(value);
            }
        }

        List<Note> notes = new ArrayList<>();
        double bpm = headerBpm > 0 ? headerBpm : 130;
        double maxBpm = bpm;
        double beat = 0;
        for (Map<String, List<String>> channels : measures.values()) {
            List<String> lengths = channels.get("02");
            double factor = lengths == null ? 1 : parseLeadingNumber(lengths.get(lengths.size() - 1));
            double beats = 4 * (factor > 0 && !Double.isInfinite(factor) ? factor : 1);
            double last = 0;
            for (Event event : events(channels, bpmDefs)) {
                double elapsed = (event.position - last) * beats;
                beat += elapsed;
                last = event.position;
                if (event.kind == 'b') {
                    bpm = event.value;
                    maxBpm = Math.max(maxBpm, bpm);
                } else {
                    notes.add(new Note(beat, event.channel, event.channel.charAt(1) == '6'));
                }
            }
            beat += (1 - last) * beats;
        }

        double chartBpm = headerBpm > 0 ? headerBpm : notes.isEmpty() ? 0 : maxBpm;
        return new Result(chartBpm, classify(chartBpm, notes));
    }

    private static Theme classify(double bpm, List<Note> notes) {
        if (tupletRatio(notes) >= DELAY_TUPLET) {
            return Theme.DELAY;
        }
        if (jackRatio(notes) >= JACK_HEAVY) {
            return Theme.GACHI;
        }
        return bpm >= HIGHSPEED_BPM ? Theme.HIGHSPEED : Theme.MIDSPEED;
    }

    private static List<Event> events(Map<String, List<String>> channels, Map<String, Double> bpmDefs) {
        List<Event> events = new ArrayList<>();
        channels.forEach((channel, dataList) -> {
            boolean note = NOTE_CHANNEL.matcher(channel).matches();
            if (!note && !channel.equals("03") && !channel.equals("08")) {
                return;
            }
            for (String data : dataList) {
                int cells = data.length() / 2;
                for (int i = 0; i < cells; i++) {
                    String id = data.substring(i * 2, i * 2 + 2).toUpperCase();
                    if (id.equals("00")) {
                        continue;
                    }
                    double position = (double) i / cells;
                    if (note) {
                        events.add(new Event(position, 'n', 0, channel));
                    } else if (channel.equals("03")) {
                        double value = parseHex(id);
                        if (value > 0) {
                            events.add(new Event(position, 'b', value, channel));
                        }
                    } else {
                        Double value = bpmDefs.get(id);
                        if (value != null && value > 0) {
                            events.add(new Event(position, 'b', value, channel));
                        }
                    }
                }
            }
        });
        events.sort(Comparator.comparingDouble(Event::position));
        return events;
    }

    /** Share of note gaps that sit on a 24th/36th style grid. */
    private static double tupletRatio(List<Note> notes) {
        int total = 0;
        int tuplet = 0;
        for (int i = 1; i < notes.size(); i++) {
            double gap = notes.get(i).beat - notes.get(i - 1).beat;
            if (gap <= SAME_BEAT) {
                continue;
            }
            total++;
            long denominator = Math.round(1 / gap);
            if (denominator >= 6 && denominator % 3 == 0) {
                tuplet++;
            }
        }
        return total == 0 ? 0 : (double) tuplet / total;
    }

    private static double jackRatio(List<Note> notes) {
        Map<String, Double> lastBeat = new HashMap<>();
        int total = 0;
        int jack = 0;
        for (Note note : notes) {
            if (note.scratch) {
                continue;
            }
            Double previous = lastBeat.put(note.channel, note.beat);
            if (previous == null) {
                continue;
            }
            total++;
            double gap = note.beat - previous;
            if (gap > SAME_BEAT && gap < JACK_BEATS) {
                jack++;
            }
        }
        return total == 0 ? 0 : (double) jack / total;
    }

    /** Like JavaScript's parseFloat: reads the number at the start and ignores the rest. */
    private static double parseLeadingNumber(String text) {
        Matcher m = NUMBER.matcher(text);
        return m.lookingAt() ? Double.parseDouble(m.group()) : Double.NaN;
    }

    private static double parseHex(String id) {
        try {
            return Integer.parseInt(id, 16);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }
}
