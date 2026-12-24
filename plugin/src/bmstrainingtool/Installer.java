package bmstrainingtool;

import bms.player.beatoraja.MainController;
import com.badlogic.gdx.Application;
import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.Array;

import java.lang.reflect.Field;

/** Waits for the game window and adds the panel to it. */
final class Installer {
    private Installer() {
    }

    static void run(Runnable whenGameStarts) {
        try {
            while (Gdx.app == null) {
                Thread.sleep(50);
            }
            whenGameStarts.run();
            Application app = Gdx.app;
            app.postRunnable(() -> install(app));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (LinkageError e) {
            Log.warn("this is not a supported beatoraja", e);
        }
    }

    private static void install(Application app) {
        try {
            // LWJGL 2 (0.8.9) keeps the listener in the application, LWJGL 3 (0.9.0) in its window.
            Field windows = field(app.getClass(), "windows");
            Object owner = windows == null ? app : ((Array<?>) windows.get(app)).first();
            Field listener = field(owner.getClass(), "listener");
            if (listener == null) {
                throw new NoSuchFieldException("listener in " + owner.getClass());
            }
            ApplicationListener game = (ApplicationListener) listener.get(owner);
            MainController main = findMain(game);
            if (main == null) {
                throw new NoSuchFieldException("MainController in " + game.getClass());
            }
            listener.set(owner, new Overlay(game, main));
            Log.info("panel installed, version " + Installer.class.getPackage().getImplementationVersion());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Log.warn("this version of beatoraja is not supported, the panel is off", e);
        }
    }

    /** The controller is a field of the listener, or of a listener that one wraps. */
    private static MainController findMain(ApplicationListener listener) throws ReflectiveOperationException {
        for (Field field : listener.getClass().getDeclaredFields()) {
            if (MainController.class.isAssignableFrom(field.getType())) {
                field.setAccessible(true);
                return (MainController) field.get(listener);
            }
            if (ApplicationListener.class.isAssignableFrom(field.getType())) {
                field.setAccessible(true);
                ApplicationListener inner = (ApplicationListener) field.get(listener);
                MainController main = inner == null || inner == listener ? null : findMain(inner);
                if (main != null) {
                    return main;
                }
            }
        }
        return null;
    }

    static Field field(Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if (field.getName().equals(name)) {
                    field.setAccessible(true);
                    return field;
                }
            }
        }
        return null;
    }
}
