package bmstrainingtool;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** An independent difficulty axis (port of web/src/recommend/categoryEngine.ts). */
enum Track {
    /** Satellite continues into Stella: 0-12 is sl0-sl12, 13-25 is st0-st12. */
    KEYS("Satellite / Stella", null, "", 0, 25),
    INSANE("発狂", "発狂BMS難易度表", "★", 1, 25),
    INSANE2("第2発狂", "第2発狂難易度表", "▼", 0, 24),
    INSANE_EASY("発狂推定 EASY", "発狂BMS難度推定表 EASY", "E★", 0, 24),
    SCRATCH("スクラッチ", "Scramble難易度表", "SB", -1, 12);

    private static final int SATELLITE_LEVELS = 13;
    private static final Pattern INTEGER = Pattern.compile("-?\\d+");
    private static final Pattern ESTIMATE_RANGE = Pattern.compile("([\\d.]*)\\.\\.\\.([\\d.]*)");

    final String label;
    final int min;
    final int max;
    private final String table;
    private final String symbol;

    Track(String label, String table, String symbol, int min, int max) {
        this.label = label;
        this.table = table;
        this.symbol = symbol;
        this.min = min;
        this.max = max;
    }

    int clamp(int level) {
        return Math.max(min, Math.min(max, level));
    }

    String format(int level) {
        if (this != KEYS) {
            return symbol + level;
        }
        return level < SATELLITE_LEVELS ? "sl" + level : "st" + (level - SATELLITE_LEVELS);
    }

    /** Gachi and delay are key-pattern categories, so they do not apply to the scratch table. */
    List<Theme> themes() {
        return this == SCRATCH
                ? List.of(Theme.MIDSPEED, Theme.HIGHSPEED, Theme.OMAKASE)
                : List.of(Theme.values());
    }

    /** The chart's level on this axis, or null when it is not listed or has no numeric level. */
    Integer levelOf(List<Tables.Entry> entries) {
        for (Tables.Entry entry : entries) {
            if (this == KEYS) {
                boolean stella = entry.table().equals("Stella");
                if (!stella && !entry.table().equals("Satellite")) {
                    continue;
                }
                Integer level = parseInteger(entry.level());
                if (level != null) {
                    return stella ? SATELLITE_LEVELS + level : level;
                }
            } else if (entry.table().equals(table)) {
                Integer level = this == INSANE_EASY ? parseEstimate(entry.level()) : parseInteger(entry.level());
                if (level != null && level >= min && level <= max) {
                    return level;
                }
            }
        }
        return null;
    }

    private static Integer parseInteger(String raw) {
        return INTEGER.matcher(raw).matches() ? Integer.valueOf(raw) : null;
    }

    /** "12.00...12.50" is level 12; the open-ended "...0.00" is 0. */
    private static Integer parseEstimate(String raw) {
        Matcher m = ESTIMATE_RANGE.matcher(raw);
        if (!m.matches()) {
            return null;
        }
        if (m.group(1).isEmpty()) {
            return 0;
        }
        try {
            return (int) Math.floor(Double.parseDouble(m.group(1)));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
