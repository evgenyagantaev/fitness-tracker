package tech.agantay.fitness;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

/**
 * v1.18.3: one audio-focus owner for every voice output of the app (run announcements, rep numbers, countdowns, beeps).
 * Asks for AUDIOFOCUS_GAIN_TRANSIENT (not MAY_DUCK), so YouTube, audiobook and music players PAUSE while the app speaks and
 * resume after the focus is abandoned. Focus is held while any speaker holds it (see {@link FocusHolds}) and released only after
 * the last tail ends, so consecutive phrases (5…1 countdown, rep counting, a queued pair of announcements) are one pause.
 * A denied request is logged and ignored: the app still speaks.
 */
final class VoiceFocus {
    private static final String TAG = "VoiceFocus";
    /** after a request that actually took focus away from another app, give the player time to pause before the first word */
    static final long SETTLE_MS = 180;

    private static VoiceFocus inst;
    static synchronized VoiceFocus get(Context c) { if (inst == null) inst = new VoiceFocus(c.getApplicationContext()); return inst; }

    private final AudioManager am;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final FocusHolds holds = new FocusHolds();
    private final AudioAttributes attrs = new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    private AudioFocusRequest req;
    private boolean held = false;
    private long heldSince = 0;
    private final Runnable check = this::check;
    private final AudioManager.OnAudioFocusChangeListener onChange = (fc) -> {
        Log.i(TAG, "focus change " + fc);
        EventLog.add("voice focus change " + fc);
    };

    private VoiceFocus(Context app) { am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE); }

    AudioAttributes attrs() { return attrs; }

    /** hold focus open-ended under `key`; @return ms the caller should wait before sound (0 if focus was already held) */
    synchronized long acquire(String key) {
        holds.acquire(key);
        return ensure();
    }

    /** the speaker under `key` is done; keep focus for `tailMs` more (a next phrase within the tail continues the same pause) */
    synchronized void release(String key, long tailMs) {
        holds.release(key, SystemClock.elapsedRealtime(), tailMs);
        schedule();
    }

    /** a one-shot sound; @return ms to wait before playing it (0 if focus was already held) */
    synchronized long holdFor(String key, long ms) {
        holds.holdFor(key, SystemClock.elapsedRealtime(), ms);
        long wait = ensure();
        schedule();
        return wait;
    }

    /** the speaker is gone (session stopped): drop its hold now */
    synchronized void drop(String key) {
        holds.drop(key);
        schedule();
    }

    synchronized boolean held() { return held; }

    private long ensure() {
        if (held || am == null) return 0;
        int r;
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                req = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attrs).setOnAudioFocusChangeListener(onChange, h).build();
                r = am.requestAudioFocus(req);
            } else {
                r = am.requestAudioFocus(onChange, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
            }
        } catch (Exception e) {
            Log.w(TAG, "request", e);
            return 0;
        }
        boolean musicWasOn = false;
        try { musicWasOn = am.isMusicActive(); } catch (Exception ignored) {}
        held = r == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        heldSince = SystemClock.elapsedRealtime();
        Log.i(TAG, "request GAIN_TRANSIENT -> " + r + " holds=" + holds.keys() + " music=" + musicWasOn);
        EventLog.add("voice focus request r=" + r + " music=" + musicWasOn + " by=" + holds.keys());
        // denied (a call, another app with exclusive focus): still speak, just without pausing others
        return held && musicWasOn ? SETTLE_MS : 0;
    }

    private void schedule() {
        h.removeCallbacks(check);
        long now = SystemClock.elapsedRealtime();
        if (!holds.prune(now)) { h.post(check); return; }
        long d = holds.nextDeadlineIn(now);
        if (d >= 0 && d != FocusHolds.OPEN) h.postDelayed(check, d + 5);
    }

    private synchronized void check() {
        long now = SystemClock.elapsedRealtime();
        if (holds.prune(now)) { schedule(); return; }
        if (!held) return;
        try {
            if (Build.VERSION.SDK_INT >= 26) { if (req != null) am.abandonAudioFocusRequest(req); }
            else am.abandonAudioFocus(onChange);
        } catch (Exception e) { Log.w(TAG, "abandon", e); }
        held = false;
        Log.i(TAG, "abandon after " + (now - heldSince) + " ms");
        EventLog.add("voice focus abandon held=" + (now - heldSince) + "ms");
    }
}
