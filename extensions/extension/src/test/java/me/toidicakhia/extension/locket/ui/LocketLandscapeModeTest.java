package me.toidicakhia.extension.locket.ui;

import static android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
import static android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
import static android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
import static android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import android.app.Activity;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.InputQueue;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import me.toidicakhia.extension.shared.reflect.TestReflect;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class LocketLandscapeModeTest {

    private static final class StubResources extends Resources {
        Configuration config;
        DisplayMetrics metrics;

        StubResources() {
            super(null, null, null);
        }

        @Override
        public Configuration getConfiguration() {
            return config;
        }

        @Override
        public DisplayMetrics getDisplayMetrics() {
            return metrics;
        }
    }

    private static final class StubDecorView extends View {
        StubDecorView() {
            super(null);
        }

        @Override
        public boolean post(Runnable action) {
            action.run();
            return true;
        }
    }

    private static final class StubWindow extends Window {
        View decorView;

        StubWindow() {
            super(null);
        }

        @Override public View getDecorView() { return decorView; }
        @Override public boolean isFloating() { return false; }
        @Override public void takeSurface(SurfaceHolder.Callback2 c) {}
        @Override public void takeInputQueue(InputQueue.Callback c) {}
        @Override public void setContentView(int layoutResID) {}
        @Override public void setContentView(View view) {}
        @Override public void setContentView(View view, ViewGroup.LayoutParams p) {}
        @Override public void addContentView(View view, ViewGroup.LayoutParams p) {}
        @Override public View getCurrentFocus() { return null; }
        @Override public LayoutInflater getLayoutInflater() { return null; }
        @Override public void setTitle(CharSequence title) {}
        @Override public void setTitleColor(int textColor) {}
        @Override public void openPanel(int featureId, KeyEvent event) {}
        @Override public void closePanel(int featureId) {}
        @Override public void togglePanel(int featureId, KeyEvent event) {}
        @Override public void invalidatePanelMenu(int featureId) {}
        @Override public boolean performPanelShortcut(int featureId, int keyCode, KeyEvent e, int flags) { return false; }
        @Override public boolean performPanelIdentifierAction(int featureId, int id, int flags) { return false; }
        @Override public void closeAllPanels() {}
        @Override public boolean performContextMenuIdentifierAction(int id, int flags) { return false; }
        @Override public void onConfigurationChanged(Configuration newConfig) {}
        @Override public void setBackgroundDrawable(Drawable drawable) {}
        @Override public void setFeatureDrawableResource(int featureId, int resId) {}
        @Override public void setFeatureDrawableUri(int featureId, Uri uri) {}
        @Override public void setFeatureDrawable(int featureId, Drawable drawable) {}
        @Override public void setFeatureDrawableAlpha(int featureId, int alpha) {}
        @Override public void setFeatureInt(int featureId, int value) {}
        @Override public void takeKeyEvents(boolean get) {}
        @Override public boolean superDispatchKeyEvent(KeyEvent event) { return false; }
        @Override public boolean superDispatchKeyShortcutEvent(KeyEvent event) { return false; }
        @Override public boolean superDispatchTouchEvent(MotionEvent event) { return false; }
        @Override public boolean superDispatchTrackballEvent(MotionEvent event) { return false; }
        @Override public boolean superDispatchGenericMotionEvent(MotionEvent event) { return false; }
        @Override public View peekDecorView() { return decorView; }
        @Override public Bundle saveHierarchyState() { return null; }
        @Override public void restoreHierarchyState(Bundle savedInstanceState) {}
        @Override protected void onActive() {}
        @Override public void setChildDrawable(int featureId, Drawable drawable) {}
        @Override public void setChildInt(int featureId, int value) {}
        @Override public boolean isShortcutKey(int keyCode, KeyEvent event) { return false; }
        @Override public void setVolumeControlStream(int streamType) {}
        @Override public int getVolumeControlStream() { return 0; }
        @Override public int getStatusBarColor() { return 0; }
        @Override public void setStatusBarColor(int color) {}
        @Override public int getNavigationBarColor() { return 0; }
        @Override public void setNavigationBarColor(int color) {}
        @Override public void setDecorCaptionShade(int decorCaptionShade) {}
        @Override public void setResizingCaptionDrawable(Drawable drawable) {}
    }

    private static final class StubActivity extends Activity {
        boolean finishing;
        boolean destroyed;
        Resources resources;
        Window window;
        int requestedOrientation = SCREEN_ORIENTATION_PORTRAIT;
        List<Integer> orientationHistory;

        @Override
        public boolean isFinishing() {
            return finishing;
        }

        @Override
        public boolean isDestroyed() {
            return destroyed;
        }

        @Override
        public Resources getResources() {
            return resources;
        }

        @Override
        public Window getWindow() {
            return window;
        }

        @Override
        public int getRequestedOrientation() {
            return requestedOrientation;
        }

        @Override
        public void setRequestedOrientation(int requestedOrientation) {
            this.requestedOrientation = requestedOrientation;
            if (orientationHistory != null) {
                orientationHistory.add(requestedOrientation);
            }
        }
    }

    private static StubActivity newActivity(int widthDp, int heightDp, int orientation, boolean withWindow) {
        Configuration config = TestReflect.allocateInstance(Configuration.class);
        config.screenWidthDp = widthDp;
        config.screenHeightDp = heightDp;
        config.orientation = orientation;

        StubResources res = TestReflect.allocateInstance(StubResources.class);
        res.config = config;

        StubActivity activity = TestReflect.allocateInstance(StubActivity.class);
        activity.resources = res;
        activity.requestedOrientation = SCREEN_ORIENTATION_PORTRAIT;
        activity.orientationHistory = new ArrayList<>();
        if (withWindow) {
            StubWindow win = TestReflect.allocateInstance(StubWindow.class);
            win.decorView = TestReflect.allocateInstance(StubDecorView.class);
            activity.window = win;
        }
        return activity;
    }

    @AfterEach
    void tearDown() {
        LocketLandscapeMode.resetForTest();
    }

    @Test
    void historyAndEditorKeepRotationUnlockedUntilBothClose() {
        var orientation = new LocketLandscapeMode.OrientationRequest();
        var current = new AtomicInteger(SCREEN_ORIENTATION_PORTRAIT);
        var requests = new ArrayList<Integer>();

        orientation.update(false, false, current::get, requests::add);
        orientation.update(true, false, current::get, requests::add);
        current.set(SCREEN_ORIENTATION_USER);
        orientation.update(true, true, current::get, requests::add);
        orientation.update(false, true, current::get, requests::add);
        assertEquals(List.of(SCREEN_ORIENTATION_USER), requests);

        orientation.update(false, false, current::get, requests::add);
        orientation.update(false, false, current::get, requests::add);
        assertEquals(List.of(SCREEN_ORIENTATION_USER, SCREEN_ORIENTATION_PORTRAIT), requests);
    }

    @Test
    void editorAloneRestoresTheMultiWindowOrientation() {
        var orientation = new LocketLandscapeMode.OrientationRequest();
        var current = new AtomicInteger(SCREEN_ORIENTATION_UNSPECIFIED);
        orientation.update(false, true, current::get, current::set);
        assertEquals(SCREEN_ORIENTATION_USER, current.get());
        orientation.update(false, false, current::get, current::set);
        assertEquals(SCREEN_ORIENTATION_UNSPECIFIED, current.get());
    }

    @Test
    void orientationRequestRespectsAlreadyUserControlledAndExternalOverrides() {
        var orientation = new LocketLandscapeMode.OrientationRequest();
        var current = new AtomicInteger(SCREEN_ORIENTATION_USER);
        var requests = new ArrayList<Integer>();

        // Already USER -> never requests a change on unlock or restore.
        orientation.update(true, false, current::get, requests::add);
        orientation.update(false, false, current::get, requests::add);
        assertTrue(requests.isEmpty());

        // Externally changed while unlocked -> restore does not clobber external choice.
        current.set(SCREEN_ORIENTATION_PORTRAIT);
        orientation.update(true, false, current::get, v -> {
            current.set(v);
            requests.add(v);
        });
        assertEquals(List.of(SCREEN_ORIENTATION_USER), requests);
        current.set(SCREEN_ORIENTATION_LANDSCAPE);
        orientation.update(false, false, current::get, requests::add);
        assertEquals(List.of(SCREEN_ORIENTATION_USER), requests);
    }

    @Test
    void appWideUnlockMatchesLandscapeFitAndBlocksCoverLayout() {
        assertTrue(LocketLandscapeMode.shouldUnlockAppWide(411, 914, false));
        assertTrue(LocketLandscapeMode.shouldUnlockAppWide(914, 411, false));
        assertFalse(LocketLandscapeMode.shouldUnlockAppWide(411, 914, true));
        assertFalse(LocketLandscapeMode.shouldUnlockAppWide(500, 400, false));
        assertFalse(LocketLandscapeMode.shouldUnlockAppWide(800, 600, false));
        assertFalse(LocketLandscapeMode.shouldUnlockAppWide(0, 914, false));
        assertFalse(LocketLandscapeMode.shouldUnlockAppWide(914, 0, false));
    }

    @Test
    void routeAndEditorHooksToggleOrientationEvenWithoutDecorView() {
        assertTrue(LocketLandscapeMode.isHistoryRoute("History"));
        assertFalse(LocketLandscapeMode.isHistoryRoute("Camera"));
        assertFalse(LocketLandscapeMode.isHistoryRoute(null));

        // Narrow screen where app-wide landscape does not fit -> only History / editor unlock rotation.
        StubActivity activity = newActivity(400, 500, Configuration.ORIENTATION_PORTRAIT, false);
        LocketLandscapeMode.install(activity);
        assertTrue(LocketLandscapeMode.isInstalledOn(activity));
        assertEquals(SCREEN_ORIENTATION_PORTRAIT, activity.requestedOrientation);

        // Entering History unlocks rotation even when window/decorView is null (fallback path).
        LocketLandscapeMode.onHomeRoute("History");
        assertEquals(SCREEN_ORIENTATION_USER, activity.requestedOrientation);

        // Leaving History restores portrait.
        LocketLandscapeMode.onHomeRoute("Camera");
        assertEquals(SCREEN_ORIENTATION_PORTRAIT, activity.requestedOrientation);

        // Photo editor toggles orientation only for the installed host activity.
        StubActivity other = newActivity(400, 500, Configuration.ORIENTATION_PORTRAIT, false);
        LocketLandscapeMode.setPhotoEditorVisible(other, true);
        assertEquals(SCREEN_ORIENTATION_PORTRAIT, activity.requestedOrientation);

        LocketLandscapeMode.setPhotoEditorVisible(activity, true);
        assertEquals(SCREEN_ORIENTATION_USER, activity.requestedOrientation);
        LocketLandscapeMode.setPhotoEditorVisible(activity, false);
        assertEquals(SCREEN_ORIENTATION_PORTRAIT, activity.requestedOrientation);
    }

    @Test
    void routeChangesPostThroughDecorViewWhenWindowIsPresent() {
        StubActivity activity = newActivity(400, 500, Configuration.ORIENTATION_PORTRAIT, true);
        LocketLandscapeMode.install(activity);
        assertEquals(SCREEN_ORIENTATION_PORTRAIT, activity.requestedOrientation);

        LocketLandscapeMode.onHomeRoute("History");
        assertEquals(SCREEN_ORIENTATION_USER, activity.requestedOrientation);
        LocketLandscapeMode.onHomeRoute("Camera");
        assertEquals(SCREEN_ORIENTATION_PORTRAIT, activity.requestedOrientation);

        // Portrait fitHistoryCard returns side untouched.
        assertEquals(320f, LocketLandscapeMode.fitHistoryCard(360f, 320f, 24f, 42f, 0f));
    }

    @Test
    void nullAndDeadActivityStatesAreGuardedSafely() {
        assertDoesNotThrow(() -> LocketLandscapeMode.install(null));
        assertFalse(LocketLandscapeMode.isInstalledOn(null));

        StubActivity dead = newActivity(914, 411, Configuration.ORIENTATION_LANDSCAPE, false);
        dead.finishing = true;
        LocketLandscapeMode.install(dead);
        assertFalse(LocketLandscapeMode.isInstalledOn(dead));

        StubActivity nullRes = TestReflect.allocateInstance(StubActivity.class);
        nullRes.resources = null;
        assertDoesNotThrow(() -> LocketLandscapeMode.install(nullRes));
        assertDoesNotThrow(() -> LocketLandscapeMode.updateOrientation(nullRes));
        assertDoesNotThrow(() -> LocketLandscapeMode.onHomeRoute("History"));
        assertEquals(320f, LocketLandscapeMode.fitHistoryCard(360f, 320f, 24f, 42f, 0f));

        StubResources resWithNullConfig = TestReflect.allocateInstance(StubResources.class);
        resWithNullConfig.config = null;
        nullRes.resources = resWithNullConfig;
        assertDoesNotThrow(() -> LocketLandscapeMode.updateOrientation(nullRes));
        assertEquals(320f, LocketLandscapeMode.fitHistoryCard(360f, 320f, 24f, 42f, 0f));
    }

    @Test
    void historySquareUsesOnlyTheHeightLeftAfterInsetsAndControls() {
        assertEquals(88f, LocketLandscapeMode.fitHistorySquare(360f, 720f, 24f, 42f, 0f));
        assertEquals(100f, LocketLandscapeMode.fitHistorySquare(600f, 100f, 24f, 42f, 16f));
        assertEquals(1f, LocketLandscapeMode.fitHistorySquare(200f, 720f, 24f, 42f, 16f));
        assertEquals(720f, LocketLandscapeMode.fitHistorySquare(Float.POSITIVE_INFINITY, 720f, 24f, 42f, 16f));
        assertEquals(720f, LocketLandscapeMode.fitHistorySquare(360f, 720f, Float.NaN, 42f, 16f));
        assertEquals(720f, LocketLandscapeMode.fitHistorySquare(0f, 720f, 24f, 42f, 16f));
    }

    @Test
    void rotatingCompactPhoneDoesNotOscillateBackToPortraitWhenConfigShrinksBelow300dp() {
        // Confirm the old Configuration-only check would have dropped below 300dp in landscape.
        assertTrue(LocketLandscapeMode.shouldUnlockAppWide(320, 568, false));
        assertFalse(LocketLandscapeMode.shouldUnlockAppWide(592, 296, false));

        // Full window is 640x320dp (portrait 320x640dp, landscape 640x320dp) at density 2.0.
        StubActivity activity = newActivity(320, 568, Configuration.ORIENTATION_PORTRAIT, true);
        StubResources res = (StubResources) activity.resources;
        DisplayMetrics metrics = TestReflect.allocateInstance(DisplayMetrics.class);
        metrics.density = 2f;
        metrics.widthPixels = 640;   // 320dp
        metrics.heightPixels = 1280; // 640dp
        res.metrics = metrics;

        assertArrayEquals(new float[] {320f, 640f}, LocketLandscapeScreen.windowSizeDp(activity), 0.01f);

        LocketLandscapeMode.install(activity);
        assertEquals(SCREEN_ORIENTATION_USER, activity.requestedOrientation);
        assertEquals(List.of(SCREEN_ORIENTATION_USER), activity.orientationHistory);

        // Rotate to landscape: Configuration shrinks to 592x296dp (excluding system bars),
        // while full window bounds swap cleanly to 640x320dp.
        res.config.screenWidthDp = 592;
        res.config.screenHeightDp = 296;
        res.config.orientation = Configuration.ORIENTATION_LANDSCAPE;
        metrics.widthPixels = 1280; // 640dp
        metrics.heightPixels = 640; // 320dp

        assertArrayEquals(new float[] {640f, 320f}, LocketLandscapeScreen.windowSizeDp(activity), 0.01f);

        LocketLandscapeMode.updateOrientation(activity);
        assertEquals(SCREEN_ORIENTATION_USER, activity.requestedOrientation);
        assertEquals(List.of(SCREEN_ORIENTATION_USER), activity.orientationHistory,
                "Portrait must NOT be requested again after rotating to landscape");

        // Direct package-private seam also stays unlocked with 640x320dp even when DisplayMetrics is absent.
        res.metrics = null;
        assertNull(LocketLandscapeScreen.windowSizeDp(activity));
        LocketLandscapeMode.updateOrientation(activity, new float[] {640f, 320f});
        assertEquals(SCREEN_ORIENTATION_USER, activity.requestedOrientation);
        assertEquals(List.of(SCREEN_ORIENTATION_USER), activity.orientationHistory);

        // And when windowSizeDp is null, Configuration fallback still applies cleanly.
        LocketLandscapeMode.updateOrientation(activity, null);
        assertEquals(SCREEN_ORIENTATION_PORTRAIT, activity.requestedOrientation);
    }

    @Test
    void windowSizeDpGuardsNullDeadAndInvalidMetrics() {
        assertNull(LocketLandscapeScreen.windowSizeDp(null));

        StubActivity dead = newActivity(320, 568, Configuration.ORIENTATION_PORTRAIT, false);
        dead.destroyed = true;
        assertNull(LocketLandscapeScreen.windowSizeDp(dead));

        StubActivity zeroDensity = newActivity(320, 568, Configuration.ORIENTATION_PORTRAIT, false);
        DisplayMetrics bad = TestReflect.allocateInstance(DisplayMetrics.class);
        bad.density = 0f;
        bad.widthPixels = 1280;
        bad.heightPixels = 640;
        ((StubResources) zeroDensity.resources).metrics = bad;
        assertNull(LocketLandscapeScreen.windowSizeDp(zeroDensity));

        bad.density = 2f;
        bad.widthPixels = 0;
        assertNull(LocketLandscapeScreen.windowSizeDp(zeroDensity));
    }

    @Test
    void reviewBoundsStayNullWhenLandscapeModeIsNotInstalled() {
        // Eligible landscape activity (914x411dp), e.g., using multi-window Auto-Rotate without Landscape Mode Unlock.
        StubActivity unpatched = newActivity(914, 411, Configuration.ORIENTATION_LANDSCAPE, false);
        DisplayMetrics metrics = TestReflect.allocateInstance(DisplayMetrics.class);
        metrics.density = 2.625f;
        metrics.widthPixels = 2400;
        metrics.heightPixels = 1080;
        ((StubResources) unpatched.resources).metrics = metrics;

        assertFalse(LocketLandscapeMode.isInstalledOn(unpatched));
        assertNull(LocketLandscapeScreen.sendEditBoundsPx(unpatched));
        assertNull(LocketLandscapeScreen.sendSaveBoundsPx(unpatched));
    }
}
