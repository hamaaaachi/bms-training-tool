package bmstrainingtool;

import bms.player.beatoraja.input.BMSPlayerInputProcessor;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Controller buttons that beatoraja has no use for: E3 and E4 on a typical controller. They are recognized by not
 * being assigned to a key, START or SELECT, so no button number has to be configured. E1 to E4 are numbered in a row
 * and E1 and E2 are START and SELECT, so the first free button after those two is E3 and a later one is E4. Only controllers the
 * game has switched on count, because beatoraja 0.9.0 also lists mice and keyboards as controllers.
 */
final class ExtraButtons {
    static final int E3 = 1;
    static final int E4 = 2;

    /** Higher indexes are axes. */
    private static final int BUTTONS = 32;

    // The controller class moved to another package in 0.9.0, so it is only reached by reflection.
    private final Method controllers;
    private final Field enabled;
    private final Field state;
    private final Field keys;
    private final Field start;
    private final Field select;

    ExtraButtons() throws ReflectiveOperationException {
        controllers = BMSPlayerInputProcessor.class.getMethod("getBMInputProcessor");
        Class<?> type = controllers.getReturnType().getComponentType();
        enabled = require(type, "enabled");
        state = require(type, "buttonstate");
        keys = require(type, "buttons");
        start = require(type, "start");
        select = require(type, "select");
    }

    private static Field require(Class<?> type, String name) throws NoSuchFieldException {
        Field field = Installer.field(type, name);
        if (field == null) {
            throw new NoSuchFieldException(name + " in " + type);
        }
        return field;
    }

    /** The buttons held down, as a combination of {@link #E3} and {@link #E4}. */
    int held(BMSPlayerInputProcessor input) throws ReflectiveOperationException {
        int held = 0;
        for (Object controller : (Object[]) controllers.invoke(input)) {
            if (!enabled.getBoolean(controller) || !hasKeys(controller)) {
                continue;
            }
            boolean[] down = (boolean[]) state.get(controller);
            int e3 = Math.max(start.getInt(controller), select.getInt(controller)) + 1;
            while (e3 < BUTTONS && isAssigned(controller, e3)) {
                e3++;
            }
            for (int button = 0; button < BUTTONS; button++) {
                if (down[button] && !isAssigned(controller, button)) {
                    held |= button <= e3 ? E3 : E4;
                }
            }
        }
        return held;
    }

    /** Without any keys set up, every button is free. That is no reason to let all of them open the panel. */
    private boolean hasKeys(Object controller) throws IllegalAccessException {
        for (int key : (int[]) keys.get(controller)) {
            if (key >= 0) {
                return true;
            }
        }
        return false;
    }

    private boolean isAssigned(Object controller, int button) throws IllegalAccessException {
        if (button == start.getInt(controller) || button == select.getInt(controller)) {
            return true;
        }
        for (int key : (int[]) keys.get(controller)) {
            if (key == button) {
                return true;
            }
        }
        return false;
    }
}
