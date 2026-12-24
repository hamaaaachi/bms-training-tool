package bmstrainingtool;

import com.badlogic.gdx.utils.Align;

import java.util.Arrays;
import java.util.List;

/** Lays out and draws the panel. Holds no session state; {@link #hit} maps a click to an action. */
final class Panel {
    enum Action {
        NONE, CARD_1, CARD_2, CARD_3, LEVEL_DOWN, LEVEL_UP, REROLL, THEME, NEXT_THEME, SETTINGS,
        CEILING_AUTO, CEILING_DOWN, CEILING_UP, PACE_DOWN, PACE_UP, NEXT_TRACK, BACK
    }

    record Hit(Action action, Theme theme) {
    }

    private static final int BACKGROUND = 0x08090e;
    private static final int RAISED = 0x11131b;
    private static final int BORDER = 0x2a2d3a;
    private static final int TEXT = 0xe8eaf0;
    private static final int DIM = 0x8b90a3;
    private static final int ACCENT = 0x7f74cc;
    private static final int WARN = 0xd1954a;

    private static final int CHOICE = 0x181b25;
    private static final int INK = 0x12121c;
    private static final int FLASH = 0xffffff;

    // One colour per function: a key and whatever it changes on screen always share it.
    private static final int[] CARD_COLORS = {0xd05a70, 0xc9a842, 0x4796c8};
    private static final int LEVEL_COLOR = 0x8b7fdc;
    private static final int MODE_COLOR = 0x4aa873;
    private static final int REROLL_COLOR = 0xc87a45;
    private static final int CEILING_COLOR = WARN;
    private static final int PACE_COLOR = 0x3fa3b5;
    private static final int BACK_COLOR = 0x9a9fb2;
    private static final int E4_COLOR = 0xc0669c;
    private static final int[] KEY_COLORS = {CARD_COLORS[0], LEVEL_COLOR, CARD_COLORS[1], LEVEL_COLOR,
            CARD_COLORS[2], MODE_COLOR, REROLL_COLOR};
    private static final int[] SETTINGS_COLORS = {CEILING_COLOR, CEILING_COLOR, PACE_COLOR, CEILING_COLOR,
            PACE_COLOR, MODE_COLOR, BACK_COLOR};
    /** Width of a key number drawn next to what the key changes, with the gap after it. */
    private static final float BADGE = 36;
    private static final float BADGE_STEP = BADGE + 12;

    private static final String[] LAMPS = {"NO PLAY", "FAILED", "ASSIST", "L-ASSIST", "EASY", "CLEAR", "HARD",
            "EX-HARD", "FULL COMBO", "PERFECT", "MAX"};
    private static final int[] LAMP_COLORS = {0x5b5b70, 0xd4475a, 0xb35ad6, 0xc88be0, 0x5fd068, 0x5ab0ff, 0xf2f2f2,
            0xffc93c, 0x5ff0e0, 0xffe27a, 0xffffff};

    private static final float HANDLE_Y = 500;
    private static final float HANDLE_W = 212;
    private static final float HANDLE_H = 60;
    private static final float X = 36;
    private static final float Y = 70;
    private static final float W = 800;
    private static final float H = 926;
    private static final float PAD = 28;
    private static final float INNER = W - PAD * 2;
    private static final float TABS_Y = 196;
    private static final float TABS_H = 58;
    private static final float CARDS_Y = 274;
    private static final float CARD_H = 150;
    private static final float CARD_GAP = 14;
    private static final float KEYS_Y = 778;
    private static final String[] KEY_LABELS = {"1曲目", "Lv −", "2曲目", "Lv ＋", "3曲目", "テーマ", "別の3曲"};
    private static final Action[] KEY_ACTIONS = {Action.CARD_1, Action.LEVEL_DOWN, Action.CARD_2, Action.LEVEL_UP,
            Action.CARD_3, Action.NEXT_THEME, Action.REROLL};
    private static final String[] SETTINGS_LABELS = {"上限自動", "上限 −", "幅 −", "上限 ＋", "幅 ＋", "モード", "戻る"};
    private static final Action[] SETTINGS_ACTIONS = {Action.CEILING_AUTO, Action.CEILING_DOWN, Action.PACE_DOWN,
            Action.CEILING_UP, Action.PACE_UP, Action.NEXT_TRACK, Action.BACK};
    private static final float OPTIONS_X = 330;
    private static final float OPTIONS_Y = 24;
    private static final float OPTIONS_W = 164;
    private static final float OPTIONS_H = 40;
    private static final float ROWS_Y = 160;
    private static final float ROW_H = 186;
    private static final float KEY_W = 128;
    private static final float KEY_GAP = 8;
    private static final float KEYS_X = 132;
    private static final float KEY_H = 56;

    private Panel() {
    }

    static Action actionOfKey(int key, boolean settings) {
        return (settings ? SETTINGS_ACTIONS : KEY_ACTIONS)[key];
    }

    static boolean contains(float x, float y) {
        return x >= X && x < X + W && y >= Y && y < Y + H;
    }

    static boolean handleContains(float x, float y) {
        return inside(x, y, 0, HANDLE_Y, HANDLE_W, HANDLE_H);
    }

    static Hit hit(Session.View view, boolean settings, float mouseX, float mouseY) {
        float x = mouseX - X;
        float y = mouseY - Y;
        for (int key = 0; key < KEY_ACTIONS.length; key++) {
            if (inside(x, y, keyX(key), keyY(key), KEY_W, KEY_H)) {
                return new Hit(actionOfKey(key, settings), null);
            }
        }
        if (inside(x, y, OPTIONS_X, OPTIONS_Y, OPTIONS_W, OPTIONS_H)) {
            return new Hit(settings ? Action.BACK : Action.SETTINGS, null);
        }
        if (settings) {
            return new Hit(Action.NONE, null);
        }
        for (int i = 0; i < Recommender.PICKS; i++) {
            if (inside(x, y, PAD, cardY(i), INNER, CARD_H)) {
                return new Hit(KEY_ACTIONS[i * 2], null);
            }
        }
        List<Theme> themes = view.track().themes();
        float tabWidth = tabWidth(themes);
        for (int i = 0; i < themes.size(); i++) {
            if (inside(x, y, PAD + i * (tabWidth + 8), TABS_Y, tabWidth, TABS_H)) {
                return new Hit(Action.THEME, themes.get(i));
            }
        }
        return new Hit(Action.NONE, null);
    }

    private static boolean inside(float x, float y, float left, float top, float w, float h) {
        return x >= left && x < left + w && y >= top && y < top + h;
    }

    private static float cardY(int i) {
        return CARDS_Y + i * (CARD_H + CARD_GAP);
    }

    private static float tabWidth(List<Theme> themes) {
        return (INNER - BADGE_STEP - 8 * (themes.size() - 1)) / themes.size();
    }

    /** White keys 1,3,5,7 on the lower row and black keys 2,4,6 between them, like the controller. */
    private static float keyX(int key) {
        return KEYS_X + key * (KEY_W + KEY_GAP) / 2;
    }

    private static float keyY(int key) {
        return KEYS_Y + (key % 2 == 0 ? KEY_H + 8 : 0);
    }

    /** @param selectedCard the card the song list is on, or -1; @param openness 0 (hidden) to 1 (fully open); @param flash key index just pressed, or -1 */
    static void draw(Painter p, Session.View view, boolean settings, int selectedCard, float openness, int flash) {
        if (openness < 1) {
            drawHandle(p, 1 - openness);
        }
        if (openness <= 0) {
            return;
        }
        p.setAlpha(openness);
        float x = X - (1 - openness) * 90;
        p.box(x - 6, Y - 4, W + 12, H + 14, 16, 0x000000, 0.35f);
        p.box(x, Y, W, H, 10, BACKGROUND, 0.96f);
        p.outline(x, Y, W, H, 10, BORDER, 1);

        drawHeader(p, view, settings, x, flash);
        if (settings) {
            drawSettings(p, view, x, flash);
        } else {
            drawThemes(p, view, x, flash);
            if (view.message() != null) {
                p.centered(view.message(), x + PAD, Y + 470, INNER, 26, DIM);
            }
            for (int i = 0; i < view.picks().size(); i++) {
                Recommender.Candidate pick = view.picks().get(i);
                if (pick == null) {
                    p.outline(x + PAD, Y + cardY(i), INNER, CARD_H, 8, BORDER, 1);
                    p.centered("このレベルには他の曲がありません", x + PAD, Y + cardY(i) + 62, INNER, 22, DIM);
                } else {
                    drawCard(p, view, pick, i, x + PAD, Y + cardY(i), i == selectedCard,
                            flash == i * 2);
                }
            }
        }
        drawKeys(p, view.theme(), x, settings, flash);
        p.setAlpha(1);
    }

    private static void drawHandle(Painter p, float a) {
        p.setAlpha(a);
        p.box(-20, HANDLE_Y, HANDLE_W + 20, HANDLE_H, 8, BACKGROUND, 0.9f);
        p.outline(-20, HANDLE_Y, HANDLE_W + 20, HANDLE_H, 8, ACCENT, 0.9f);
        p.text("E3", 16, 511, 15, LEVEL_COLOR);
        p.text("トレーニング ›", 16, 532, 20, TEXT);
        p.setAlpha(1);
    }

    private static void drawHeader(Painter p, Session.View view, boolean settings, float x, int flash) {
        p.text(settings ? "オプション" : "今日のトレーニング", x + PAD, Y + 28, 30, TEXT);
        tile(p, x + OPTIONS_X, Y + OPTIONS_Y, OPTIONS_W, OPTIONS_H, E4_COLOR, false);
        p.centered(settings ? "E4  戻る" : "E4  オプション", x + OPTIONS_X, Y + OPTIONS_Y + 11, OPTIONS_W, 19, TEXT);
        String level = view.track().format(view.level());
        p.text(level, x + W - PAD - 260, Y + 26, 66, TEXT, 1, 260, Align.right);
        if (settings) {
            p.text(climbing(view), x + PAD, Y + 84, 21, LEVEL_COLOR);
            return;
        }
        p.text(view.track().label, x + PAD, Y + 74, 21, MODE_COLOR);
        String done = "今日  " + view.today().plays() + "曲  /  " + String.format("%,d", view.today().notes()) + "打鍵";
        float doneW = p.text(done, x + PAD, Y + 108, 19, DIM);
        p.text(climbing(view), x + PAD + doneW + 22, Y + 108, 19, LEVEL_COLOR);

        String ceiling = view.ceiling() == null ? "上限 未検出" : "上限 " + view.track().format(view.ceiling())
                + (view.manualCeiling() != null ? "（手動）" : "（自動）");
        p.text(ceiling, x + W - PAD - 260, Y + 108, 19, view.ceiling() == null ? DIM : WARN, 1, 260, Align.right);

        // Where today's level sits on the whole axis, with the ceiling marked.
        float barY = Y + 156;
        badge(p, "2", x + PAD, barY - 13, LEVEL_COLOR, flash == 1);
        badge(p, "4", x + PAD + INNER - BADGE, barY - 13, LEVEL_COLOR, flash == 3);
        float barX = x + PAD + BADGE_STEP;
        float barW = INNER - BADGE_STEP * 2;
        float range = view.track().max - view.track().min;
        float position = (view.level() - view.track().min) / range;
        p.box(barX, barY, barW, 10, 5, BORDER, 1);
        p.box(barX, barY, Math.max(10, barW * position), 10, 5, LEVEL_COLOR, 1);
        if (view.ceiling() != null) {
            float mark = barX + barW * (view.ceiling() - view.track().min) / range;
            p.box(mark - 3, barY - 6, 6, 22, 3, WARN, 1);
        }
        p.box(barX + barW * position - 9, barY - 4, 18, 18, 9, TEXT, 1);
    }

    /** What the automatic level does next. */
    private static String climbing(Session.View view) {
        int next = Recommender.nextLevel(view.track(), view.level(), view.ceiling(), view.pace().amount());
        if (next == view.level()) {
            return view.level() == view.track().max ? "最高レベル" : "上限の手前で維持";
        }
        return "あと" + (view.pace().songs() - view.progress()) + "曲で " + view.track().format(next);
    }

    private static void drawSettings(Painter p, Session.View view, float x, int flash) {
        Track track = view.track();
        String ceiling = view.ceiling() == null ? "未検出" : track.format(view.ceiling());
        drawSetting(p, x, 0, "今日の上限", CEILING_COLOR);
        drawSetting(p, x, 1, "レベルアップ幅", PACE_COLOR);
        drawSetting(p, x, 2, "モード", MODE_COLOR);

        float left = x + PAD + 26;
        float right = x + PAD + INNER - 26;
        float width = right - left - BADGE_STEP * 2;
        p.text(ceiling, left, rowY(0) + 58, 40, TEXT);
        badge(p, "2", left, rowY(0) + 126, CEILING_COLOR, flash == 1);
        badge(p, "4", right - BADGE, rowY(0) + 126, CEILING_COLOR, flash == 3);
        drawCeilingSlider(p, view, left + BADGE_STEP, rowY(0) + 124, width);
        // Key 1 is lit while the ceiling is the detected one.
        boolean automatic = view.manualCeiling() == null;
        badge(p, "1", right - 200, rowY(0) + 24, CEILING_COLOR, flash == 0);
        choice(p, right - 200 + BADGE_STEP, rowY(0) + 24, 200 - BADGE_STEP, BADGE, CEILING_COLOR, automatic);
        p.centered(automatic ? "自動 ON" : "自動に戻す", right - 200 + BADGE_STEP, rowY(0) + 33, 200 - BADGE_STEP, 18,
                automatic ? TEXT : DIM);

        badge(p, "3", left, rowY(1) + 96, PACE_COLOR, flash == 2);
        badge(p, "5", right - BADGE, rowY(1) + 96, PACE_COLOR, flash == 4);
        List<String> paces = Pace.PRESETS.stream().map(pace -> pace.songs() + "曲 +" + pace.amount()).toList();
        drawChoices(p, paces, Pace.PRESETS.indexOf(view.pace()), left + BADGE_STEP, rowY(1) + 82, width, PACE_COLOR);
        List<String> tracks = Arrays.stream(Track.values())
                .map(t -> t == Track.KEYS ? "SL / ST" : t == Track.INSANE_EASY ? "推定 EASY" : t.label).toList();
        drawChoices(p, tracks, track.ordinal(), left, rowY(2) + 82, right - left - BADGE_STEP, MODE_COLOR);
        badge(p, "6", right - BADGE, rowY(2) + 96, MODE_COLOR, flash == 5);
    }

    /** A key number in its function's colour, placed where the key takes effect. */
    private static void badge(Painter p, String key, float x, float y, int rgb, boolean pressed) {
        tile(p, x, y, BADGE, BADGE, rgb, pressed);
        p.centered(key, x, y + 7, BADGE, 23, pressed ? INK : rgb);
    }

    /** Something to press: a dark face with a thin edge and a lit strip in its function's colour. */
    private static void tile(Painter p, float x, float y, float w, float h, int rgb, boolean pressed) {
        p.box(x, y, w, h, 5, pressed ? FLASH : CHOICE, 1);
        if (!pressed) {
            p.box(x, y, w, h, 5, rgb, 0.10f);
            p.outline(x, y, w, h, 5, rgb, 0.55f);
            p.box(x + 5, y + h - 5, w - 10, 3, 1, rgb, 1);
        }
    }

    /** One of several states; the current one is tinted and underlined. */
    private static void choice(Painter p, float x, float y, float w, float h, int rgb, boolean selected) {
        p.box(x, y, w, h, 5, CHOICE, 1);
        if (selected) {
            p.box(x, y, w, h, 5, rgb, 0.45f);
            p.outline(x, y, w, h, 5, rgb, 1);
        }
    }

    private static float rowY(int row) {
        return Y + ROWS_Y + row * (ROW_H + CARD_GAP);
    }

    /** The whole level axis: filled up to today's level, dimmer up to where climbing stops, a knob at the ceiling. */
    private static void drawCeilingSlider(Painter p, Session.View view, float left, float top, float width) {
        Track track = view.track();
        float labelW = 58;
        float barX = left + labelW;
        float barW = width - labelW * 2;
        float barY = top + 15;
        p.text(track.format(track.min), left, top + 11, 18, DIM);
        p.text(track.format(track.max), barX + barW, top + 11, 18, DIM, 1, labelW, Align.right);

        float unit = barW / (track.max - track.min);
        float levelX = barX + unit * (view.level() - track.min);
        float lastX = barX + unit * (track.clamp(Recommender.lastLevel(track, view.ceiling())) - track.min);
        p.box(barX, barY, barW, 10, 5, BORDER, 1);
        if (lastX > levelX) {
            p.box(barX, barY, lastX - barX, 10, 5, 0x453f78, 1);
        }
        if (levelX > barX) {
            p.box(barX, barY, levelX - barX, 10, 5, LEVEL_COLOR, 1);
        }
        for (int level = track.min; level <= track.max; level++) {
            p.box(barX + unit * (level - track.min) - 1, barY + 15, 2, 6, 1, DIM, 0.6f);
        }
        p.box(levelX - 9, barY - 4, 18, 18, 9, TEXT, 1);
        if (view.ceiling() != null) {
            float ceilingX = barX + unit * (view.ceiling() - track.min);
            p.box(ceilingX - 7, barY - 12, 14, 34, 7, WARN, 1);
        }
    }

    /** Every choice side by side, with the current one lit. */
    private static void drawChoices(Painter p, List<String> labels, int selected, float left, float top, float width,
                                    int rgb) {
        float w = (width - 6 * (labels.size() - 1)) / labels.size();
        for (int i = 0; i < labels.size(); i++) {
            float x = left + i * (w + 6);
            choice(p, x, top, w, 64, rgb, i == selected);
            p.centered(labels.get(i), x, top + 22, w, 20, i == selected ? TEXT : DIM);
        }
    }

    private static void drawSetting(Painter p, float x, int row, String name, int rgb) {
        float left = x + PAD;
        p.box(left, rowY(row), INNER, ROW_H, 8, RAISED, 1);
        p.outline(left, rowY(row), INNER, ROW_H, 8, BORDER, 1);
        p.box(left, rowY(row) + 8, 4, ROW_H - 16, 1, rgb, 1);
        p.text(name, left + 26, rowY(row) + 26, 22, rgb);
    }

    private static void drawThemes(Painter p, Session.View view, float x, int flash) {
        badge(p, "6", x + PAD + INNER - BADGE, Y + TABS_Y + 11, view.theme().rgb, flash == 5);
        List<Theme> themes = view.track().themes();
        float w = tabWidth(themes);
        for (int i = 0; i < themes.size(); i++) {
            Theme theme = themes.get(i);
            float left = x + PAD + i * (w + 8);
            boolean selected = theme == view.theme();
            choice(p, left, Y + TABS_Y, w, TABS_H, theme.rgb, selected);
            p.centered(theme.label, left, Y + TABS_Y + 18, w, 23, selected ? TEXT : DIM);
        }
    }

    private static void drawCard(Painter p, Session.View view, Recommender.Candidate pick, int index, float x, float y,
                                 boolean selected, boolean pressed) {
        Song song = pick.song();
        int lamp = Math.max(0, Math.min(LAMPS.length - 1, song.clear()));
        p.box(x, y, INNER, CARD_H, 8, RAISED, 1);
        p.box(x, y, INNER, CARD_H, 8, CARD_COLORS[index], pressed ? 0.35f : selected ? 0.22f : 0.05f);
        p.outline(x, y, INNER, CARD_H, 8, pressed || selected ? CARD_COLORS[index] : BORDER, 1);
        p.box(x + 14, y + 25, 5, 100, 2, LAMP_COLORS[lamp], 1);

        // The key to press, in the same colour as on the keyboard below.
        tile(p, x + 38, y + 25, 66, 100, CARD_COLORS[index], pressed);
        p.centered(String.valueOf(index * 2 + 1), x + 38, y + 50, 66, 46, pressed ? INK : CARD_COLORS[index]);

        float textX = x + 126;
        float textW = INNER - 126 - 24;
        String title = song.subtitle().isEmpty() ? song.title() : song.title() + " " + song.subtitle();
        p.text(title, textX, y + 22, 30, TEXT, 1, textW, Align.left);
        p.text(song.artist(), textX, y + 62, 19, DIM, 1, textW, Align.left);

        // Newly loaded difficulty tables can move a chart that is already on screen to another level.
        Integer level = view.track().levelOf(song.tables());
        float chipX = textX;
        chipX += chip(p, view.track().format(level == null ? view.level() : level), chipX, y + 96, LEVEL_COLOR) + 8;
        chipX += chip(p, pick.category().label, chipX, y + 96, pick.category().rgb) + 18;
        String bpm = song.minBpm() == song.maxBpm() ? "BPM " + song.maxBpm()
                : "BPM " + song.minBpm() + "-" + song.maxBpm();
        chipX += p.text(bpm, chipX, y + 104, 19, TEXT) + 20;
        p.text(String.format("%,d", song.notes()) + " notes", chipX, y + 104, 19, TEXT);
        p.text(LAMPS[lamp], x + INNER - 224, y + 104, 19, lamp == 0 ? DIM : LAMP_COLORS[lamp], 1, 200, Align.right);
    }

    private static float chip(Painter p, String text, float x, float y, int rgb) {
        float w = p.measure(text, 18) + 24;
        p.box(x, y, w, 34, 5, rgb, 0.16f);
        p.outline(x, y, w, 34, 5, rgb, 0.7f);
        p.text(text, x + 12, y + 9, 18, rgb);
        return w;
    }

    private static void drawKeys(Painter p, Theme theme, float x, boolean settings, int flash) {
        for (int key = 0; key < KEY_LABELS.length; key++) {
            Action action = actionOfKey(key, settings);
            int rgb = action == Action.NEXT_THEME ? theme.rgb : (settings ? SETTINGS_COLORS : KEY_COLORS)[key];
            tile(p, x + keyX(key), Y + keyY(key), KEY_W, KEY_H, rgb, flash == key);
            p.centered((key + 1) + "  " + (settings ? SETTINGS_LABELS : KEY_LABELS)[key], x + keyX(key), Y + keyY(key) + 18, KEY_W, 20,
                    flash == key ? INK : TEXT);
        }
    }
}
