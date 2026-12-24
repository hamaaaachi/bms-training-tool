package bmstrainingtool;

import bms.player.beatoraja.BMSPlayerMode;
import bms.player.beatoraja.Config;
import bms.player.beatoraja.MainController;
import bms.player.beatoraja.MainState;
import bms.player.beatoraja.SystemSoundManager.SoundType;
import bms.player.beatoraja.input.BMSPlayerInputProcessor;
import bms.player.beatoraja.result.MusicResult;
import bms.player.beatoraja.select.MusicSelector;
import bms.player.beatoraja.select.bar.Bar;
import bms.player.beatoraja.select.bar.SongBar;
import bms.player.beatoraja.song.SongData;
import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * Wraps beatoraja's application listener: the game renders first, then the panel is drawn on top.
 * If anything here fails, the panel is switched off and the game carries on without it.
 */
final class Overlay implements ApplicationListener {
    private static final long SEEN_NANOS = 1_500_000_000L;
    /** Keys mashed to leave the result screen must not start the next song. */
    private static final long SETTLE_NANOS = 700_000_000L;
    private static final long HOLD_NANOS = 350_000_000L;
    private static final long FLASH_NANOS = 160_000_000L;
    private static final int INPUT_14KEYS = 2;
    private static final int SECOND_SIDE = 9;
    private static final float SLIDE_SECONDS = 0.18f;

    private final ApplicationListener game;
    private final MainController main;
    private final Field inputTime;
    private final Method readChart;
    private final ExtraButtons extraButtons = new ExtraButtons();

    private Session session;
    private Painter painter;
    private boolean broken;
    private boolean open;
    private boolean settings;
    private float openness;
    private boolean gated;

    private MainState lastState;
    private long enteredAt;
    private Session.View shownView;
    private long shownSince;
    private boolean seenReported;
    private final boolean[] keys = new boolean[7];
    private final SongList songList = new SongList();
    private String unlisted;
    private int extras;
    private boolean openedByPress;
    private long pressedAt;
    private int flashKey = -1;
    private long flashSince;

    Overlay(ApplicationListener game, MainController main) throws ReflectiveOperationException {
        this.game = game;
        this.main = main;
        // MainController skips its whole input step until the clock passes this value.
        inputTime = MainController.class.getDeclaredField("prevtime");
        inputTime.setAccessible(true);
        readChart = MusicSelector.class.getDeclaredMethod("readChart", SongData.class, Bar.class);
        readChart.setAccessible(true);
    }

    @Override
    public void render() {
        if (!broken) {
            guard(this::gateInput);
        }
        game.render();
        if (!broken) {
            guard(this::update);
        }
    }

    private void guard(Step step) {
        try {
            step.run();
        } catch (Exception | LinkageError e) {
            broken = true;
            Log.warn("the panel has been switched off", e);
            try {
                inputTime.setLong(main, 0);
            } catch (IllegalAccessException impossible) {
                Log.warn("input could not be handed back", impossible);
            }
        }
    }

    private interface Step {
        void run() throws Exception;
    }

    /** While the panel is open the controller belongs to it, except while the game's own options are up. */
    private void gateInput() throws IllegalAccessException {
        boolean gate = open && session != null && main.getCurrentState() instanceof MusicSelector && !wantsGame();
        if (gate) {
            inputTime.setLong(main, Long.MAX_VALUE);
        } else if (gated) {
            main.getInputProcessor().resetAllKeyChangedTime();
            inputTime.setLong(main, 0);
        }
        gated = gate;
    }

    /** START and SELECT bring up the game's options. The panel makes way and comes back when they are gone. */
    private boolean gameOptionsUp() {
        BMSPlayerInputProcessor input = main.getInputProcessor();
        return input.startPressed() || input.isSelectPressed()
                || main.getCurrentState() instanceof MusicSelector selector && selector.getPanelState() != 0;
    }

    private boolean wantsGame() {
        BMSPlayerInputProcessor input = main.getInputProcessor();
        if (gameOptionsUp()) {
            return true;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.ESCAPE)) {
            return true;
        }
        for (int key = Input.Keys.F1; key <= Input.Keys.F12; key++) {
            if (Gdx.input.isKeyPressed(key)) {
                return true;
            }
        }
        boolean mouse = Gdx.input.isButtonPressed(Input.Buttons.LEFT) || input.getScroll() != 0;
        return mouse && painter != null && !Panel.contains(painter.mouseX(), painter.mouseY());
    }

    private void update() throws ReflectiveOperationException {
        MainState state = main.getCurrentState();
        boolean entered = state != lastState;
        lastState = state;
        if (entered) {
            enteredAt = System.nanoTime();
        }
        if (entered && state instanceof MusicResult && session != null) {
            SongData played = main.getPlayerResource().getSongdata();
            if (played != null && main.getPlayerResource().getPlayMode().mode == BMSPlayerMode.Mode.PLAY) {
                session.songFinished(played.getSha256());
            }
        }
        if (!(state instanceof MusicSelector selector)) {
            openness = 0;
            return;
        }
        if (session == null) {
            start();
        }
        BMSPlayerInputProcessor input = main.getInputProcessor();
        if (entered) {
            // Keys still held from the previous screen must not count as presses here.
            copyKeys(input);
            extras |= heldExtras(input);
            openedByPress = false;
        }

        Session.View view = session.view();
        boolean makeWay = gameOptionsUp();
        handleToggle(input, makeWay);
        if (open && gated && !makeWay) {
            handleInput(selector, input, view);
        } else {
            copyKeys(input);
        }
        reportSeen(view);
        if (main.getCurrentState() != selector) {
            return;
        }

        if (open && makeWay) {
            openness = 0;
            return;
        }
        float step = Gdx.graphics.getDeltaTime() / SLIDE_SECONDS;
        openness = Math.max(0, Math.min(1, openness + (open ? step : -step)));
        int flash = System.nanoTime() - flashSince < FLASH_NANOS ? flashKey : -1;
        painter.begin();
        Panel.draw(painter, view, settings, selectedCard(selector, view), 1 - (1 - openness) * (1 - openness), flash);
        painter.end();
    }

    private void start() {
        Config config = main.getConfig();
        Path score = Path.of(config.getPlayerpath(), main.getPlayerConfig().getId(), "score.db");
        painter = new Painter(config.getSystemfontpath());
        session = new Session(Path.of("bms-training-tool", "data"), Path.of(config.getSongpath()), score,
                main.getPlayerConfig().getId());
        session.start();
    }

    /**
     * Pressing E3 opens the panel at once. After a short press it stays until the next press; after a long one it
     * closes on release. E4 switches to the options and back, only while the panel is open.
     * Tab and a click on the handle open and close it as well. While the game's options are up only the release counts.
     */
    private void handleToggle(BMSPlayerInputProcessor input, boolean makeWay) throws ReflectiveOperationException {
        long now = System.nanoTime();
        int held = heldExtras(input);
        int pressed = makeWay ? 0 : held & ~extras;
        boolean released = (extras & ~held & ExtraButtons.E3) != 0;
        extras = held;
        if ((pressed & ExtraButtons.E3) != 0) {
            openedByPress = !open;
            pressedAt = now;
            setOpen(!open);
        } else if (released && openedByPress && open && now - pressedAt > HOLD_NANOS) {
            setOpen(false);
        } else if ((pressed & ExtraButtons.E4) != 0 && open) {
            settings = !settings;
            main.getCurrentState().play(SoundType.OPTION_CHANGE);
        }
        if (makeWay) {
            return;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.TAB)
                || (!open && Gdx.input.justTouched() && Panel.handleContains(painter.mouseX(), painter.mouseY()))) {
            setOpen(!open);
        }
    }

    private int heldExtras(BMSPlayerInputProcessor input) throws ReflectiveOperationException {
        return extraButtons.held(input);
    }

    private void setOpen(boolean value) {
        open = value;
        settings = false;
        main.getCurrentState().play(open ? SoundType.FOLDER_OPEN : SoundType.FOLDER_CLOSE);
    }

    private void handleInput(MusicSelector selector, BMSPlayerInputProcessor input, Session.View view)
            throws ReflectiveOperationException {
        for (int i = 0; i < 7; i++) {
            if (isKeyDown(input, i) && !keys[i]) {
                flashKey = i;
                flashSince = System.nanoTime();
                perform(selector, new Panel.Hit(Panel.actionOfKey(i, settings), null), view);
            }
        }
        int turn = 0;
        if (Gdx.input.isKeyJustPressed(Input.Keys.RIGHT)) {
            turn++;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.LEFT)) {
            turn--;
        }
        if (turn != 0 && !settings) {
            session.moveTheme(turn > 0 ? 1 : -1);
            selector.play(SoundType.OPTION_CHANGE);
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.UP)) {
            perform(selector, new Panel.Hit(Panel.actionOfKey(3, settings), null), view);
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.DOWN)) {
            perform(selector, new Panel.Hit(Panel.actionOfKey(1, settings), null), view);
        }
        if (Gdx.input.justTouched() && Panel.contains(painter.mouseX(), painter.mouseY())) {
            input.setMousePressed();
            perform(selector, Panel.hit(view, settings, painter.mouseX(), painter.mouseY()), view);
        }
        copyKeys(input);
    }

    private void copyKeys(BMSPlayerInputProcessor input) {
        for (int i = 0; i < keys.length; i++) {
            keys[i] = isKeyDown(input, i);
        }
    }

    /** With the song list set to 14 keys, either side works, as in the game itself. */
    private boolean isKeyDown(BMSPlayerInputProcessor input, int key) {
        return input.getKeyState(key)
                || main.getPlayerConfig().getMusicselectinput() == INPUT_14KEYS && input.getKeyState(key + SECOND_SIDE);
    }

    private void perform(MusicSelector selector, Panel.Hit hit, Session.View view)
            throws ReflectiveOperationException {
        switch (hit.action()) {
            case CARD_1 -> choose(selector, view, 0);
            case CARD_2 -> choose(selector, view, 1);
            case CARD_3 -> choose(selector, view, 2);
            case LEVEL_DOWN -> session.moveLevel(-1);
            case LEVEL_UP -> session.moveLevel(1);
            case NEXT_TRACK -> session.nextTrack();
            case SETTINGS -> settings = true;
            case BACK -> settings = false;
            case CEILING_DOWN -> session.moveCeiling(-1);
            case CEILING_UP -> session.moveCeiling(1);
            case CEILING_AUTO -> session.detectCeiling();
            case PACE_DOWN -> session.movePace(-1);
            case PACE_UP -> session.movePace(1);
            case REROLL -> session.reroll();
            case THEME -> session.setTheme(hit.theme());
            case NEXT_THEME -> session.moveTheme(1);
            case NONE -> {
                return;
            }
        }
        if (main.getCurrentState() == selector) {
            selector.play(SoundType.OPTION_CHANGE);
        }
    }

    /** The card whose chart the cursor of the song list is on, or -1. Pressing its key starts it. */
    private static int selectedCard(MusicSelector selector, Session.View view) {
        for (int i = 0; i < view.picks().size(); i++) {
            if (view.picks().get(i) != null && SongList.isSelected(selector, view.picks().get(i).song())) {
                return i;
            }
        }
        return -1;
    }

    /** The first press takes the song list to the chart, the next one plays it from there. */
    private void choose(MusicSelector selector, Session.View view, int index) throws ReflectiveOperationException {
        if (index >= view.picks().size() || view.picks().get(index) == null
                || System.nanoTime() - enteredAt < SETTLE_NANOS) {
            return;
        }
        Song song = view.picks().get(index).song();
        if (SongList.isSelected(selector, song)) {
            selector.selectSong(BMSPlayerMode.PLAY);
            return;
        }
        SongData[] found = selector.getSongDatabase().getSongDatas("sha256", song.sha256());
        SongData chart = Arrays.stream(found).filter(s -> s.getPath() != null).findFirst().orElse(null);
        if (chart == null) {
            Log.info("chart is no longer in the song database: " + song.title());
            return;
        }
        if (!song.sha256().equals(unlisted)) {
            // A filter in the song list can hide the chart. The next press then plays it without the list.
            boolean moved = songList.moveTo(selector, song, chart);
            unlisted = moved ? null : song.sha256();
            if (!moved) {
                Log.info("not shown in the song list: " + song.title());
            }
            return;
        }
        selector.selectSong(BMSPlayerMode.PLAY);
        readChart.invoke(selector, chart, new SongBar(chart));
    }

    private void reportSeen(Session.View view) {
        long now = System.nanoTime();
        if (view != shownView || !open || settings) {
            shownView = view;
            shownSince = now;
            seenReported = false;
        } else if (!seenReported && now - shownSince > SEEN_NANOS) {
            seenReported = true;
            session.markSeen(view);
        }
    }

    @Override
    public void create() {
        game.create();
    }

    @Override
    public void resize(int width, int height) {
        game.resize(width, height);
    }

    @Override
    public void pause() {
        game.pause();
    }

    @Override
    public void resume() {
        game.resume();
    }

    @Override
    public void dispose() {
        game.dispose();
    }
}
