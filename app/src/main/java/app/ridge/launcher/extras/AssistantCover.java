package app.ridge.launcher.extras;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.PixelCopy;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;

/**
 * Hides Google TV's assistant while the lights button uses it (from My TV Home). The cover starts as a
 * picture of Ridge and then keeps copying Ridge's own window, which goes on drawing underneath, so the
 * sky and the selection keep moving. A copy holds only Ridge, never the assistant drawn over it.
 */
public final class AssistantCover {

    private static final String TAG = "RidgeLights";
    private final AccessibilityService service;
    private final Runnable bringBack;
    private final Handler handler = new Handler(Looper.getMainLooper());

    public AssistantCover(AccessibilityService service, Runnable bringBack) {
        this.service = service;
        this.bringBack = bringBack;
    }

    private static final long QUIET_MS = 1500;   // lift the cover this long after the last assistant screen
    private static final long FRAME_MS = 33;
    private ImageView coverView;
    private Window source;
    /** Two pictures taking turns: one on screen, one being copied into. */
    private Bitmap shown, next;
    private int frames;
    private long since;
    private final Runnable copy = new Runnable() {
        public void run() {
            final Window w = source;
            final Bitmap into = next;
            if (coverView == null || w == null || into == null) return;
            try {
                PixelCopy.request(w, into, new PixelCopy.OnPixelCopyFinishedListener() {
                    public void onPixelCopyFinished(int result) {
                        if (coverView == null || into != next) return;   // lifted or replaced meanwhile
                        if (result == PixelCopy.SUCCESS) {
                            coverView.setImageBitmap(into);
                            next = shown;
                            shown = into;
                            frames++;
                        }
                        handler.postDelayed(copy, FRAME_MS);
                    }
                }, handler);
            } catch (Exception e) {   // Ridge's window not there for a moment: keep the last picture
                handler.postDelayed(copy, 200);
            }
        }
    };
    private long hideUntil = 0;
    /** Not before this time: the assistant's message box ("movie night") stays 3-4 s after a
     *  press and draws over everything, with no event when it goes (measured 25 Nov). */
    private long coverAtLeastUntil = 0;
    private final Runnable lift = new Runnable() {
        public void run() {
            long wait = coverAtLeastUntil - System.currentTimeMillis();
            if (wait > 0) { handler.postDelayed(this, wait); return; }
            uncover();
        }
    };
    /** The hard limit: never removed by checkHidden, so the cover can never stay up (seen stuck
     *  on 25 Nov when the assistant flashed by and Ridge never "came back to the front"). */
    private final Runnable liftAtMost = new Runnable() { public void run() { uncover(); } };

    /**
     * Covers the screen with this picture, then with live copies of the window it came from, and hides
     * the assistant for at least minMs, at most maxMs.
     */
    @SuppressWarnings("deprecation")   // FLAG_FULLSCREEN: still the simplest way to cover the whole TV screen
    public void hideAssistant(Bitmap picture, Window window, long minMs, long maxMs) {
        uncover();
        hideUntil = System.currentTimeMillis() + maxMs;
        coverAtLeastUntil = System.currentTimeMillis() + minMs;
        try {
            ImageView v = new ImageView(service);
            v.setImageBitmap(picture);
            v.setScaleType(ImageView.ScaleType.FIT_XY);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_FULLSCREEN,
                    PixelFormat.OPAQUE);
            ((WindowManager) service.getSystemService(Context.WINDOW_SERVICE)).addView(v, lp);
            coverView = v;
            source = window;
            shown = picture;
            next = Bitmap.createBitmap(picture.getWidth(), picture.getHeight(), Bitmap.Config.ARGB_8888);
            frames = 0;
            since = System.currentTimeMillis();
            handler.postDelayed(copy, FRAME_MS);
        } catch (Exception e) {
            Log.w(TAG, "cover failed " + e);
        }
        handler.postDelayed(liftAtMost, maxMs);
        handler.postDelayed(lift, maxMs);
    }

    /** The watcher calls this on every change of the app in front. */
    public void onFront(String frontPkg) {
        if (System.currentTimeMillis() > hideUntil) return;
        if (Lights.ASSISTANT.equals(frontPkg)) {
            handler.removeCallbacks(lift);
            handler.postDelayed(new Runnable() { public void run() { bringBack.run(); } }, 150);
            // If Ridge was still on top underneath, no "came to front" event follows: lift anyway.
            handler.postDelayed(lift, 150 + QUIET_MS);
        } else if (service.getPackageName().equals(frontPkg)) {
            handler.removeCallbacks(lift);
            handler.postDelayed(lift, QUIET_MS);
        }
    }

    public void uncover() {
        handler.removeCallbacks(lift);
        handler.removeCallbacks(liftAtMost);
        hideUntil = 0;
        handler.removeCallbacks(copy);
        source = null;
        shown = next = null;
        if (coverView == null) return;
        Log.i(TAG, "cover lifted after " + (System.currentTimeMillis() - since) + " ms, " + frames + " live frames");
        try { ((WindowManager) service.getSystemService(Context.WINDOW_SERVICE)).removeView(coverView); }
        catch (Exception ignored) { }
        coverView = null;
    }
}
