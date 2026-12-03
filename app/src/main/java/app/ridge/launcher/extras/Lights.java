package app.ridge.launcher.extras;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.PixelCopy;
import android.view.View;

import app.ridge.launcher.home.HomeWatch;

import java.util.List;

/**
 * The lights button (from My TV Home). Bulbs are reached through Google Home, so a
 * routine's phrase ("normal lights", "movie night", "lights off") is typed to Google TV's assistant,
 * exactly like saying it into the remote. The routines live in Google Home and run silently.
 * To keep the assistant out of sight and earshot:
 *  - a live copy of Ridge covers the screen while it works (AssistantCover);
 *  - should it ever speak, the TV is muted only while its voice plays (its voice shares the
 *    TV's main volume on this TV), and un-muted right after.
 * A new press is accepted 1.5 s after the last one (or once the assistant has finished talking).
 */
public class Lights {

    private static final String TAG = "RidgeLights";
    /** Google TV's assistant (it runs the lights routines). */
    public static final String ASSISTANT = "com.google.android.katniss";
    private static final long HIDE_AT_MOST_MS = 7000;   // safety: never cover the screen longer
    private static final long HIDE_AT_LEAST_MS = 5000;  // the assistant's message box stays 3-4 s after a press
    private static final long BUSY_IF_SILENT_MS = 1500; // routines don't talk: accept the next press soon
    private static final long MUTE_AT_MOST_MS = 6000;   // safety: never stay muted longer than this
    private static final long WAIT_FOR_VOICE_MS = 9000;   // give up waiting for the assistant's voice
    private static final long BUSY_IF_NOT_MUTED_MS = 5000;   // when you had muted the TV yourself
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** True from a press until it is safe to send the next one; the button ignores presses meanwhile. */
    private static volatile boolean busy = false;
    private static final Runnable notBusy = new Runnable() { public void run() { busy = false; } };

    /** Called by the page (any thread). Returns false, and does nothing, while a switch is still going. */
    public static synchronized boolean tryStart() {
        if (busy) return false;
        busy = true;
        return true;
    }

    public static void send(final Activity home, final String say) {
        final Handler h = MAIN;
        // Give the page a moment to show the button's new state, then copy the screen exactly and
        // lay that picture over everything before the assistant appears.
        h.postDelayed(new Runnable() {
            public void run() {
                final AssistantCover cover = HomeWatch.getCover();
                View root = home.getWindow().getDecorView();
                if (cover == null || root.getWidth() == 0) { command(home, say, h); return; }
                final Bitmap pic = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
                try {
                    PixelCopy.request(home.getWindow(), pic, new PixelCopy.OnPixelCopyFinishedListener() {
                        public void onPixelCopyFinished(int result) {
                            if (result == PixelCopy.SUCCESS) cover.hideAssistant(pic, home.getWindow(), HIDE_AT_LEAST_MS, HIDE_AT_MOST_MS);
                            else Log.w(TAG, "screen picture failed " + result);
                            command(home, say, h);
                        }
                    }, h);
                } catch (Exception e) {
                    Log.w(TAG, "screen picture failed " + e);
                    command(home, say, h);
                }
            }
        }, 150);
    }

    // ---------------- Keeping the assistant quiet (in case it ever speaks) ----------------
    // The routines don't speak. If the assistant does (a plain command, or Google changes it), its
    // voice shares the main volume, so the TV is muted the moment its voice player appears (it
    // starts with a little silence) and un-muted shortly after that player goes away. A TV you had
    // muted yourself is left alone.
    private static void quiet(final AudioManager audio, final Handler h) {
        if (audio.isStreamMute(AudioManager.STREAM_MUSIC)) {
            h.postDelayed(notBusy, BUSY_IF_NOT_MUTED_MS);
            return;
        }
        final boolean[] muted = { false };
        final AudioManager.AudioPlaybackCallback[] watch = new AudioManager.AudioPlaybackCallback[1];
        final Runnable finish = new Runnable() {
            public void run() {
                h.removeCallbacks(this);
                audio.unregisterAudioPlaybackCallback(watch[0]);
                if (muted[0]) audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
                muted[0] = false;
                busy = false;
            }
        };
        watch[0] = new AudioManager.AudioPlaybackCallback() {
            @Override
            public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> playing) {
                boolean talking = false;
                for (AudioPlaybackConfiguration c : playing) {
                    if (c.getAudioAttributes().getUsage() == AudioAttributes.USAGE_ASSISTANT) talking = true;
                }
                if (talking && !muted[0]) {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0);
                    muted[0] = true;
                    h.removeCallbacks(finish);
                    h.postDelayed(finish, MUTE_AT_MOST_MS);   // safety: never stay muted longer
                } else if (talking) {
                    h.removeCallbacks(finish);
                    h.postDelayed(finish, MUTE_AT_MOST_MS);
                } else if (muted[0]) {
                    h.removeCallbacks(finish);
                    h.postDelayed(finish, 250);   // a little margin after the last word
                }
            }
        };
        audio.registerAudioPlaybackCallback(watch[0], h);
        h.postDelayed(finish, WAIT_FOR_VOICE_MS);   // the assistant never spoke: stop watching
        // Routines are silent: accept the next press soon, while still watching for a voice.
        h.postDelayed(new Runnable() { public void run() { if (!muted[0]) busy = false; } }, BUSY_IF_SILENT_MS);
    }

    /** The phrase for each mode: three household routines in Google Home with these starting phrases. */
    public static String commandFor(String mode) {
        if ("dim".equals(mode)) return "movie night";
        if ("on".equals(mode)) return "normal lights";
        return "lights off";
    }

    /** Keeps the assistant quiet and sends it the command. */
    private static void command(final Activity home, final String say, final Handler h) {
        quiet((AudioManager) home.getSystemService(Activity.AUDIO_SERVICE), h);

        try {
            home.startActivity(new Intent("android.search.action.GLOBAL_SEARCH")
                    .setPackage(ASSISTANT).putExtra("query", say)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        } catch (Exception e) {
            Log.w(TAG, "lights command failed " + e);
        }
    }
}
