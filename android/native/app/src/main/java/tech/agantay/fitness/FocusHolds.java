package tech.agantay.fitness;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * v1.18.3: pure bookkeeping for {@link VoiceFocus} (no Android types, unit-tested). Every speaker holds focus under its own key:
 * open-ended while it is talking, or until a deadline (the tail after the last phrase). Focus is needed while any hold is live,
 * so back-to-back phrases from one or several speakers keep the other app paused instead of flapping pause/resume.
 */
final class FocusHolds {
    static final long OPEN = Long.MAX_VALUE;
    private final Map<String, Long> until = new HashMap<>();

    /** hold open-ended (speaking now) */
    void acquire(String key) { until.put(key, OPEN); }

    /** stop speaking: keep the hold for a tail of `tailMs` */
    void release(String key, long now, long tailMs) {
        Long u = until.get(key);
        if (u == null) return;
        long t = now + Math.max(0, tailMs);
        until.put(key, u == OPEN ? t : Math.max(u, t));
    }

    /** a one-shot sound (beep, a counted number): hold at least until now + ms, never shortens an existing hold */
    void holdFor(String key, long now, long ms) {
        Long u = until.get(key);
        long t = now + Math.max(0, ms);
        if (u == null || (u != OPEN && u < t)) until.put(key, t);
    }

    void drop(String key) { until.remove(key); }

    /** drop expired holds; @return true if focus is still needed */
    boolean prune(long now) {
        for (Iterator<Map.Entry<String, Long>> it = until.entrySet().iterator(); it.hasNext(); ) {
            if (it.next().getValue() <= now) it.remove();
        }
        return !until.isEmpty();
    }

    boolean any() { return !until.isEmpty(); }

    /** ms until the next deadline (OPEN if only open-ended holds, -1 if none) */
    long nextDeadlineIn(long now) {
        long best = OPEN;
        for (long u : until.values()) if (u != OPEN && u - now < best) best = Math.max(0, u - now);
        return until.isEmpty() ? -1 : best;
    }

    /** for logs */
    String keys() { return until.keySet().toString(); }
}
