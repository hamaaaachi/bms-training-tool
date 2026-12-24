package bmstrainingtool;

import java.util.List;

/** How fast the level climbs: so many levels after so many songs. */
record Pace(int songs, int amount) {
    /** The web version's presets, from slow to fast. */
    static final List<Pace> PRESETS =
            List.of(new Pace(3, 1), new Pace(2, 1), new Pace(1, 1), new Pace(1, 2), new Pace(1, 3));

    Pace move(int step) {
        int index = PRESETS.indexOf(this) + step;
        return PRESETS.get(Math.max(0, Math.min(PRESETS.size() - 1, index)));
    }

    String label() {
        return songs + "曲で" + amount + "レベル";
    }
}
