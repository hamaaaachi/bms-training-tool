package bmstrainingtool;

import java.util.List;

/** A 7-key chart from songdata.db joined with the player's score. */
record Song(String sha256, String md5, String title, String subtitle, String artist, String path, int minBpm,
            int maxBpm, int notes, int clear, int playCount, List<Tables.Entry> tables) {
}
