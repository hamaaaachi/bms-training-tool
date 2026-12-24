package bmstrainingtool;

import bms.player.beatoraja.select.BarManager;
import bms.player.beatoraja.select.MusicSelector;
import bms.player.beatoraja.select.bar.Bar;
import bms.player.beatoraja.select.bar.FolderBar;
import bms.player.beatoraja.select.bar.SongBar;
import bms.player.beatoraja.song.FolderData;
import bms.player.beatoraja.song.SongData;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Path;

/** Moves the game's own song list, as if the player had opened the folders by hand. */
final class SongList {
    private static final int MAX_DEPTH = 32;

    private final Field bars;

    SongList() throws NoSuchFieldException {
        bars = BarManager.class.getDeclaredField("currentsongs");
        bars.setAccessible(true);
    }

    static boolean isSelected(MusicSelector selector, Song song) {
        return isChart(selector.getBarManager().getSelected(), song);
    }

    /** Opens the folder a chart is in and puts the cursor on it. False when the list does not show it there. */
    boolean moveTo(MusicSelector selector, Song song, SongData chart) throws IllegalAccessException {
        BarManager manager = selector.getBarManager();
        boolean inFolder = manager.getDirectory().size > 0 && manager.getDirectory().last() instanceof FolderBar;
        if (inFolder && selectChart(manager, song)) {
            selector.selectedBarMoved();
            return true;
        }
        manager.updateBar(null);
        for (int depth = 0; depth < MAX_DEPTH; depth++) {
            if (selectChart(manager, song)) {
                selector.selectedBarMoved();
                return true;
            }
            FolderBar folder = selectFolderAround(manager, chart);
            // The folder is selected first, so that leaving it later returns the cursor to it.
            if (folder == null || !manager.updateBar(folder)) {
                break;
            }
        }
        // A folder with songs right below it hides its deeper folders, so those can only be opened directly.
        if (manager.updateBar(folderOf(selector, chart)) && selectChart(manager, song)) {
            selector.selectedBarMoved();
            return true;
        }
        return false;
    }

    /** The game lists charts under the folder that contains their song's folder. */
    private static FolderBar folderOf(MusicSelector selector, SongData chart) {
        Path songFolder = absolute(chart.getPath()).getParent();
        Path folder = songFolder.getParent() == null ? songFolder : songFolder.getParent();
        FolderData data = new FolderData();
        data.setPath(folder + File.separator);
        data.setTitle(folder.getFileName() == null ? folder.toString() : folder.getFileName().toString());
        return new FolderBar(selector, data, chart.getParent());
    }

    private boolean selectChart(BarManager manager, Song song) throws IllegalAccessException {
        Bar[] shown = (Bar[]) bars.get(manager);
        for (int i = 0; i < shown.length; i++) {
            if (isChart(shown[i], song)) {
                select(manager, i, shown.length);
                return true;
            }
        }
        return false;
    }

    private FolderBar selectFolderAround(BarManager manager, SongData chart) throws IllegalAccessException {
        Path file = absolute(chart.getPath());
        Bar[] shown = (Bar[]) bars.get(manager);
        for (int i = 0; i < shown.length; i++) {
            if (shown[i] instanceof FolderBar folder && folder.getFolderData() != null
                    && (folder.getCRC().equals(chart.getParent())
                    || file.startsWith(absolute(folder.getFolderData().getPath())))) {
                select(manager, i, shown.length);
                return folder;
            }
        }
        return null;
    }

    /** The game takes a position from 0 to 1; the middle of the entry survives its rounding. */
    private static void select(BarManager manager, int index, int count) {
        manager.setSelectedPosition((index + 0.5f) / count);
    }

    private static boolean isChart(Bar bar, Song song) {
        return bar instanceof SongBar chart && chart.existsSong()
                && song.sha256().equals(chart.getSongData().getSha256());
    }

    private static Path absolute(String path) {
        return Path.of(path).toAbsolutePath().normalize();
    }
}
