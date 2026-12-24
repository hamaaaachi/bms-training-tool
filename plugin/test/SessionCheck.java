package bmstrainingtool;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;

/** Plays through a session on the sandbox's library without the game. Run with sessioncheck.js. */
public final class SessionCheck {
    private static Session session;

    public static void main(String[] args) throws Exception {
        session = open(args);
        Session.View v = await(x -> filled(x) == 3);
        int start = v.level();

        for (int slot : new int[]{1, 0, 2, 2}) {
            Session.View before = v;
            v = play(before, slot);
            check(v.level() == before.level() + 1, "one song, one level");
            check(allNew(before, v), "a level-up replaces all three");
        }
        check(v.level() == start + 4, "one level per song by default");

        Session.View quiet = v;
        session.songFinished("not one of the picks");
        Thread.sleep(3000);
        v = session.view();
        check(v.level() == quiet.level() && keptExcept(quiet, v, -1), "other charts change nothing");

        v = act(() -> session.movePace(-2));
        check(v.pace().equals(new Pace(3, 1)), "slowest pace");
        for (int song = 1; song <= 3; song++) {
            Session.View before = v;
            v = play(before, 0);
            check(v.level() == before.level() + (song == 3 ? 1 : 0), "3 songs per level, song " + song);
            check(song == 3 ? allNew(before, v) : keptExcept(before, v, 0),
                    song == 3 ? "the level-up replaces all three" : "without a level-up only slot 0 changes");
        }

        v = act(() -> session.movePace(9));
        check(v.pace().equals(new Pace(1, 3)), "fastest pace");
        int detected = v.detectedCeiling();
        int wanted = v.level() + 3;
        for (int i = detected; i != wanted; i += Integer.signum(wanted - i)) {
            int step = Integer.signum(wanted - i);
            v = act(() -> session.moveCeiling(step));
        }
        check(v.ceiling() == wanted && v.manualCeiling() == wanted, "manual ceiling");
        for (int i = 0; i < 2; i++) {
            Session.View before = v;
            v = play(before, 1);
            check(v.level() == wanted - 1, "stops one below the manual ceiling");
            boolean climbed = v.level() != before.level();
            check(climbed ? allNew(before, v) : keptExcept(before, v, 1),
                    climbed ? "climbing to the ceiling replaces all three" : "only slot 1 changes at the ceiling");
        }

        Session.View saved = v;
        session = open(args);
        v = await(x -> filled(x) > 0);
        check(v.level() == saved.level() && v.ceiling() == wanted && v.pace().equals(saved.pace()),
                "level, ceiling and pace survive a restart");
        v = act(session::detectCeiling);
        check(v.manualCeiling() == null && v.ceiling() == detected, "back to the detected ceiling");
        System.out.println("PASSED (level " + start + " to " + v.level() + ", detected ceiling " + detected + ")");
        System.exit(0);
    }

    private static Session open(String[] args) {
        Session result = new Session(Path.of(args[2]), Path.of(args[0]), Path.of(args[1]), "check");
        result.start();
        return result;
    }

    private static Session.View act(Runnable action) throws InterruptedException {
        Session.View before = session.view();
        action.run();
        return await(v -> !v.pace().equals(before.pace())
                || !java.util.Objects.equals(v.manualCeiling(), before.manualCeiling()));
    }

    /** Waits for the slot itself: the difficulty tables arriving in the background also publish a view. */
    private static Session.View play(Session.View before, int slot) throws InterruptedException {
        session.songFinished(sha(before, slot));
        return await(v -> filled(v) == 3 && !sha(v, slot).equals(sha(before, slot)));
    }

    private static Session.View await(Predicate<Session.View> condition) throws InterruptedException {
        for (int i = 0; i < 1500; i++) {
            Session.View v = session.view();
            if (condition.test(v)) {
                return v;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("timed out at " + session.view());
    }

    private static long filled(Session.View v) {
        return v.picks().stream().filter(p -> p != null).count();
    }

    private static String sha(Session.View v, int slot) {
        return v.picks().get(slot).song().sha256();
    }

    private static int levelOf(Session.View v, int slot) {
        return v.track().levelOf(v.picks().get(slot).song().tables());
    }

    private static boolean allNew(Session.View before, Session.View after) {
        for (int i = 0; i < 3; i++) {
            if (before.picks().stream().anyMatch(after.picks().get(i)::equals) || levelOf(after, i) != after.level()) {
                return false;
            }
        }
        return true;
    }

    private static boolean keptExcept(Session.View before, Session.View after, int slot) {
        for (int i = 0; i < 3; i++) {
            if ((i == slot) == sha(before, i).equals(sha(after, i))) {
                return false;
            }
        }
        return List.of(sha(after, 0), sha(after, 1), sha(after, 2)).stream().distinct().count() == 3;
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what + ": " + session.view());
        }
        System.out.println("ok  " + what);
    }
}
