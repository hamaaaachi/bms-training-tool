package bmstrainingtool;

import java.util.logging.Level;
import java.util.logging.Logger;

/** Writes to beatoraja's own log. */
final class Log {
    private Log() {
    }

    static void info(String message) {
        Logger.getGlobal().info("[BMS Training Tool] " + message);
    }

    static void warn(String message, Throwable cause) {
        Logger.getGlobal().log(Level.WARNING, "[BMS Training Tool] " + message, cause);
    }
}
