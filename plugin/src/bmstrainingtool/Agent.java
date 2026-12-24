package bmstrainingtool;

import com.sun.jna.Function;
import com.sun.jna.WString;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.net.URISyntaxException;
import java.nio.charset.Charset;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Loaded with -javaagent, by beatoraja.l4j.ini or the start script. It must not mention libGDX or beatoraja classes: a JVM without
 * them, such as a helper tool that inherited the option, would refuse to start.
 */
public final class Agent {
    /** java.exe reads extra options from this variable. */
    private static final String CHILD_OPTIONS = "JDK_JAVA_OPTIONS";

    private Agent() {
    }

    public static void premain(String arguments, Instrumentation instrumentation) {
        // IR workers and helper tools inherit the option, but have no use for the panel.
        // beatoraja 0.9.0 starts the launcher, and then the game, as child processes without -javaagent.
        boolean startsChildren =
                Agent.class.getClassLoader().getResource("bms/player/beatoraja/DesktopLauncher.class") != null;
        if (!isBeatoraja(System.getProperty("sun.java.command", ""), startsChildren)) {
            return;
        }
        String original = System.getenv(CHILD_OPTIONS);
        if (startsChildren) {
            try {
                Path jar = Path.of(Agent.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                String option = "\"-javaagent:" + readable(jar).toString().replace('\\', '/') + "\"";
                if (original == null || !original.contains(jar.getFileName().toString())) {
                    setVariable(original == null ? option : original + " " + option, instrumentation);
                }
            } catch (URISyntaxException | ReflectiveOperationException | RuntimeException | LinkageError e) {
                Log.warn("the game process could not be given the panel", e);
            }
        }
        Thread thread = new Thread(() -> Installer.run(() -> {
            if (startsChildren) {
                // This is the game: what it starts from now on needs no panel.
                try {
                    setVariable(null, instrumentation);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    // Harmless: helper tools then load the panel's jar and ignore it.
                    Log.warn("the option for child processes was not removed", e);
                }
            }
        }), "bms-training-tool-agent");
        thread.setDaemon(true);
        thread.start();
    }

    /** The game is started by its main class (the exe, and the game's own child processes) or with -jar. */
    private static boolean isBeatoraja(String command, boolean hasLauncher) {
        if (command.startsWith("bms.player.beatoraja.")) {
            return command.startsWith("bms.player.beatoraja.MainLoader")
                    || command.startsWith("bms.player.beatoraja.DesktopLauncher");
        }
        return hasLauncher && command.toLowerCase(Locale.ROOT).contains(".jar");
    }

    /**
     * java.exe reads the variable in the system's code page. A folder name that does not fit in it would keep the
     * game from starting, so the path is then given relative to the game's folder.
     */
    private static Path readable(Path jar) {
        String encoding = System.getProperty("sun.jnu.encoding", "US-ASCII");
        if (Charset.forName(encoding).newEncoder().canEncode(jar.toString())) {
            return jar;
        }
        return Path.of("").toAbsolutePath().relativize(jar);
    }

    /**
     * Changes the environment that child processes of this one inherit. Java itself has no way to do that. Outside
     * Windows the variable has to be set before the game is started.
     */
    private static void setVariable(String value, Instrumentation instrumentation)
            throws ReflectiveOperationException {
        if (!System.getProperty("os.name", "").startsWith("Windows")) {
            return;
        }
        Function.getFunction("kernel32", "SetEnvironmentVariableW")
                .invokeInt(new Object[]{new WString(CHILD_OPTIONS), value == null ? null : new WString(value)});
        // ProcessBuilder.environment(), which the game calls, starts from a copy that Java made earlier.
        instrumentation.redefineModule(Object.class.getModule(), Set.of(), Map.of(),
                Map.of("java.lang", Set.of(Agent.class.getModule())), Set.of(), Map.of());
        Field copy = Class.forName("java.lang.ProcessEnvironment").getDeclaredField("theEnvironment");
        copy.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, String> environment = (Map<String, String>) copy.get(null);
        if (value == null) {
            environment.remove(CHILD_OPTIONS);
        } else {
            environment.put(CHILD_OPTIONS, value);
        }
    }
}
