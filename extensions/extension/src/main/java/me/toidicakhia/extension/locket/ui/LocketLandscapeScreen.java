/*
 * Copyright (C) 2026 toidicakhia
 *
 * This file is part of morphe-app-patches.
 *
 * morphe-app-patches is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * morphe-app-patches is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with morphe-app-patches.  If not, see <https://www.gnu.org/licenses/>.
 */
// Landscape places for the controls of Locket's home screens.

package me.toidicakhia.extension.locket.ui;

import static me.toidicakhia.extension.locket.ui.LocketComposePin.Origin.PAGE;
import static me.toidicakhia.extension.locket.ui.LocketComposePin.Origin.SELF;
import static me.toidicakhia.extension.locket.ui.LocketComposePin.Origin.WINDOW;

import android.app.Activity;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Insets;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Surface;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import me.toidicakhia.extension.locket.camera.LocketCompactPreviewScale;
import me.toidicakhia.extension.locket.camera.LocketLandscapeLayout;
import me.toidicakhia.extension.locket.debug.LocketLogger;
import me.toidicakhia.extension.shared.reflect.Reflect;

/**
 * Hands out the landscape place of each home screen control. Locket's own controls are moved, not
 * replaced: they are recognized by the test tags and animation labels Locket already gives them.
 */
@SuppressWarnings({"unused", "deprecation"})
public final class LocketLandscapeScreen {

    private static final String MEMORIES = "memories-page";
    private static final String CHATS = "chats-page";
    /** Locket's own name for the sheet with the profile and its settings. */
    private static final String PROFILE_MENU = "user-menu";
    private static final String SHEET_LIST = "sheet-list";
    private static final String SHEET_DETAIL = "sheet-detail";
    private static final String SHEET = "sheet";
    private static final String TITLE = "page-title";
    private static final String HISTORY_REPLY = "history-reply";
    private static final String HISTORY_CARD = "history-card";
    private static final String PREVIEW = "camera-preview";
    private static final String LEFT_CONTROL = "camera-left-control";
    private static final String SHUTTER = "camera-shutter";
    private static final String SEND_HEADER = "send-header";
    private static final String SEND_SAVE = "send-save";
    /** Labels Locket passes to its animated containers. */
    private static final String RIGHT_CONTROLS = "right controls";
    private static final String FOOTER = "capture footer";
    private static final String FOOTER_CAPTURE = "capture footer:capture";
    private static final String FOOTER_REVIEW = "capture footer:review";

    private static final float REPLY_MEASURE_MIN_WIDTH_DP = 332f;
    private static final int WATCH_TAG_KEY = 0x5C1A0001;
    private static final String TAG = "LocketLandscapeScreen";
    private static final Set<String> TAGS = new HashSet<>(Arrays.asList("home-rollcall", "home-friends-filter",
            "home-profile", "home-floating-navigation", "home-bottom-ramp", "home-history-accessories", "history-grid",
            "journal-navigator", "journal-side-ramps", "inbox-bottom-ramp", "history-card-byline",
            "history-activity-pill"));

    private static final class Snapshot {
        final int key;
        final LocketLandscapeLayout layout;
        final float density;

        Snapshot(int key, LocketLandscapeLayout layout, float density) {
            this.key = key;
            this.layout = layout;
            this.density = density;
        }
    }

    private static volatile Snapshot cached;

    private LocketLandscapeScreen() {}

    // ------------------------------------------------------------------
    // Hooks
    // ------------------------------------------------------------------

    /** Hook: {@code Modifier.testTag} ({@code Ledh;->g0}). */
    public static Object tagged(Object modifier, String tag) {
        return tag != null && TAGS.contains(tag) ? pinned(modifier, tag) : modifier;
    }

    /** Hook: {@code AnimatedContent} ({@code Lko9;->d}); its transition argument is not used. */
    public static Object labeled(Object targetState, Object modifier, Object transition, String label) {
        if (RIGHT_CONTROLS.equals(label)) {
            return pinned(modifier, RIGHT_CONTROLS);
        }
        if (FOOTER.equals(label)) {
            return pinned(modifier, Boolean.TRUE.equals(targetState) ? FOOTER_REVIEW : FOOTER_CAPTURE);
        }
        return modifier;
    }

    /** Hook: one of Locket's three swipeable pages. The middle one holds the camera, which places its own parts. */
    public static Object homePage(Object modifier, int page) {
        return page == 1 ? modifier : pinned(modifier, page == 0 ? MEMORIES : CHATS);
    }

    /** Hook: the panel of a sheet ({@code Lx19;}). */
    public static Object sheetPanel(Object modifier, Object sheet) {
        return pinned(modifier, classifySheet(sheet));
    }

    static String classifySheet(Object sheet) {
        if (sheet == null) {
            return SHEET;
        }
        try {
            String name = sheetName(Reflect.readField(sheet, "w"));
            if (PROFILE_MENU.equals(name)) {
                return SHEET_LIST;
            }
            Object host = Reflect.readField(sheet, "X");
            Object openList = host != null ? Reflect.readField(host, "b") : null;
            if (openList instanceof List<?>) {
                for (Object open : (List<?>) openList) {
                    if (PROFILE_MENU.equals(sheetName(open))) {
                        return SHEET_DETAIL;
                    }
                }
            }
        } catch (RuntimeException error) {
            LocketLogger.w(TAG, "Unknown sheet", error);
        }
        return SHEET;
    }

    private static String sheetName(Object sheet) {
        return sheet != null ? Reflect.<String>readField(sheet, "a") : null;
    }

    /** Hook: the word Memories or Chat at the top of those pages. */
    public static Object pageTitle(Object modifier) {
        return pinned(modifier, TITLE);
    }

    /** Hook: square photo in the History viewer. */
    public static Object historyCard(Object modifier) {
        return pinned(modifier, HISTORY_CARD);
    }

    /** Hook: box around the closed reply bar, which would cut the bar off if only that moved. */
    public static Object historyReply(Object modifier) {
        return pinned(modifier, HISTORY_REPLY);
    }

    /**
     * Landscape right-rail bounds for the History viewer quick actions:
     * {@code {railLeftDp, railTopDp, railRightDp, maxBottomDp, windowWidthDp}}, where
     * {@code maxBottomDp} clears the byline by 4dp. {@code null} keeps them upright above the photo.
     */
    public static float[] historyActionsArea() {
        LocketComposeBridge.observeWindow();
        LocketLandscapeLayout places = places(LocketLandscapeMode.host());
        if (places == null) {
            return null;
        }
        return new float[] {
            places.rightRail[0],
            places.rightRail[1],
            places.rightRail[2],
            places.byline[1] - 4f,
            places.width
        };
    }

    /**
     * Where the quick actions of the History viewer go: how far right of the middle, and their top,
     * in dp. {@code null} keeps them above the photo.
     */
    public static float[] historyActions(float actionsWidth) {
        float[] area = historyActionsArea();
        if (area == null) {
            return null;
        }
        float center = (area[0] + area[2]) / 2f;
        float furthest = area[2] - LocketLandscapeLayout.MARGIN_DP - actionsWidth / 2f;
        float nearest = area[0] + LocketLandscapeLayout.MARGIN_DP + actionsWidth / 2f;
        float clampedCenter = nearest <= furthest ? Math.max(nearest, Math.min(center, furthest)) : center;
        return new float[] {clampedCenter - area[4] / 2f, area[1]};
    }

    /** Hook: square viewfinder. */
    public static Object cameraPreview(Object modifier) {
        return pinned(modifier, PREVIEW);
    }

    /** Hook: gallery or flash, left of the shutter when upright. */
    public static Object cameraLeftControl(Object modifier) {
        return pinned(modifier, LEFT_CONTROL);
    }

    /** Hook: shutter, which turns into the send button. */
    public static Object cameraShutter(Object modifier) {
        return pinned(modifier, SHUTTER);
    }

    /** Hook: shutter size in dp, otherwise a share of the window height. */
    public static float shutterSize(float size) {
        LocketComposeBridge.observeWindow();
        LocketLandscapeLayout places = places(LocketLandscapeMode.host());
        return places != null ? places.main[2] - places.main[0] : size;
    }

    /** Hook: how far Locket turns its camera icons, from a phone held upright, to match how it is held now. */
    public static int iconDegrees(int degrees) {
        LocketComposeBridge.observeWindow();
        Activity activity = LocketLandscapeMode.host();
        if (!LocketUiKit.isActivityAlive(activity)) {
            return degrees;
        }
        Display display = resolveDisplay(activity);
        if (display == null) {
            return degrees;
        }
        // The screen already turned this far by itself.
        int screen = display.getRotation() * 90;
        return (degrees - screen + 360) % 360;
    }

    /** Hook: whether the landscape layout is currently active. */
    public static boolean isLandscape() {
        LocketComposeBridge.observeWindow();
        return places(LocketLandscapeMode.host()) != null;
    }

    /** Hook: number of columns in the History grid. */
    public static int historyGridColumns(int stock) {
        LocketComposeBridge.observeWindow();
        LocketLandscapeLayout places = places(LocketLandscapeMode.host());
        if (places == null) {
            return stock;
        }
        return places.page[2] - places.page[0] >= 500f ? 5 : 4;
    }

    /** Hook: square photo side length in the Memories day viewer, in dp. */
    public static float memoriesDayPhotoSize(float stockSide, float maxWidth, float maxHeight) {
        LocketComposeBridge.observeWindow();
        LocketLandscapeLayout places = places(LocketLandscapeMode.host());
        if (places == null) {
            return stockSide;
        }
        return Math.min(stockSide, Math.max(120f, maxHeight - 216f));
    }

    /** Hook: horizontal padding beside the photo in the Memories day viewer, in dp. */
    public static float memoriesDaySidePadding(float stockPad, float maxWidth, float photoSize) {
        LocketComposeBridge.observeWindow();
        LocketLandscapeLayout places = places(LocketLandscapeMode.host());
        if (places == null) {
            return stockPad;
        }
        return Math.max(12f, (maxWidth - photoSize) / 2f);
    }

    /** Hook: outer horizontal padding of the History reply bar, in dp. */
    public static float historyReplyOuterHorizontalPadding(float stock) {
        LocketComposeBridge.observeWindow();
        return places(LocketLandscapeMode.host()) != null ? 8f : stock;
    }

    /** Hook: horizontal padding of the review recipient strip, in dp. */
    public static float recipientStripHorizontalPadding(float stock) {
        LocketComposeBridge.observeWindow();
        return places(LocketLandscapeMode.host()) != null ? 12f : stock;
    }

    /** Hook: background sheet scale in a stacked sheet presentation. */
    public static float sheetStackScale(float stock) {
        LocketComposeBridge.observeWindow();
        return places(LocketLandscapeMode.host()) != null ? 1.0f : stock;
    }

    /** Hook: background sheet dim alpha in a stacked sheet presentation. */
    public static float sheetStackDimAlpha(float stock) {
        LocketComposeBridge.observeWindow();
        return places(LocketLandscapeMode.host()) != null ? 0.0f : stock;
    }

    /** Hook: "Send to..." header on the review screen. */
    public static Object sendHeader(Object modifier) {
        return pinned(modifier, SEND_HEADER);
    }

    /** Hook: Save button on the review screen. */
    public static Object sendSave(Object modifier) {
        return pinned(modifier, SEND_SAVE);
    }

    /** Window-pixel bounds of the landscape review Save button, or {@code null} when upright or unpatched. */
    public static float[] sendSaveBoundsPx(Activity activity) {
        Activity resolved = activity != null ? activity : LocketLandscapeMode.host();
        if (!LocketLandscapeMode.isInstalledOn(resolved)) {
            return null;
        }
        Snapshot snap = snapshot(resolved);
        return snap != null && snap.layout != null ? toPx(snap.layout.sendSave, snap.density) : null;
    }

    /** Window-pixel bounds of the landscape review Edit button, or {@code null} when upright or unpatched. */
    public static float[] sendEditBoundsPx(Activity activity) {
        Activity resolved = activity != null ? activity : LocketLandscapeMode.host();
        if (!LocketLandscapeMode.isInstalledOn(resolved)) {
            return null;
        }
        Snapshot snap = snapshot(resolved);
        return snap != null && snap.layout != null ? toPx(snap.layout.sendEdit, snap.density) : null;
    }

    private static float[] toPx(float[] dp, float density) {
        return new float[] {dp[0] * density, dp[1] * density, dp[2] * density, dp[3] * density};
    }

    private static Object pinned(Object modifier, String key) {
        return LocketComposePin.pin(modifier, key, LocketLandscapeScreen::targetFor);
    }

    // ------------------------------------------------------------------
    // Places
    // ------------------------------------------------------------------

    private static LocketComposePin.Target targetFor(String key) {
        Snapshot snap = snapshot(LocketLandscapeMode.host());
        if (snap == null || snap.layout == null) {
            return null;
        }
        LocketLandscapeLayout places = snap.layout;
        float density = snap.density;
        switch (key) {
            case "home-rollcall":
                return target(places, density, places.rollcall, false, WINDOW);
            case "home-friends-filter":
            case TITLE:
                return target(places, density, places.friends, false, WINDOW);
            case "home-profile":
                return target(places, density, places.profile, false, WINDOW);
            case "home-floating-navigation":
                return target(places, density, places.dock, false, WINDOW);
            case "home-history-accessories":
                return target(places, density, places.accessories, true, WINDOW);
            case "journal-navigator":
                // Full window bounds undo the calendar page's -44dp/+72dp offset so the header and
                // scrubber stay on screen while the backdrop covers the whole display.
                return target(places, density, new float[] {0f, 0f, places.width, places.height}, true, WINDOW);
            case "home-bottom-ramp":
            case "inbox-bottom-ramp":
            case "journal-side-ramps":
                // Fades between a page and the upright controls over it; the rail covers nothing.
                return target(places, density, new float[4], true, WINDOW);
            case SHEET_LIST:
                return target(places, density, places.list, true, PAGE);
            case SHEET_DETAIL:
                return target(places, density, places.detail, true, PAGE);
            case SHEET:
                return target(places, density, places.sheet, true, PAGE);
            case MEMORIES:
                return target(places, density, places.calendar, true, SELF);
            case CHATS:
                return target(places, density, places.page, true, SELF);
            case "history-grid":
                return target(places, density, places.page, true, PAGE);
            case "history-card-byline":
                return target(places, density, places.byline, true, PAGE);
            case "history-activity-pill":
                return target(places, density, places.replyBox, true, PAGE);
            case HISTORY_REPLY: {
                // Measure wide enough for "Send message..." + 4 emojis, then scale smoothly into the rail.
                float measureWidthDp = Math.max(places.reply[2] - places.reply[0], REPLY_MEASURE_MIN_WIDTH_DP);
                float measureHeightDp = places.replyBox[3] - places.replyBox[1];
                return target(places, density, places.replyBox, true, PAGE, measureWidthDp, measureHeightDp);
            }
            case HISTORY_CARD:
            case PREVIEW:
                return target(places, density, places.viewfinder, true, PAGE);
            case LEFT_CONTROL:
                return target(places, density, places.lower, false, PAGE);
            case SHUTTER:
                return target(places, density, places.main, false, PAGE);
            case RIGHT_CONTROLS:
                return target(places, density, places.upper, false, PAGE);
            case FOOTER_REVIEW:
                return target(places, density, places.recipients, true, PAGE);
            case FOOTER_CAPTURE:
                return target(places, density, places.historyLabel, true, PAGE);
            case SEND_HEADER:
                return target(places, density, places.sendHeader, false, PAGE);
            case SEND_SAVE:
                return target(places, density, places.sendSave, false, PAGE);
            default:
                return null;
        }
    }

    private static LocketComposePin.Target target(LocketLandscapeLayout places, float density, float[] dp,
            boolean fill, LocketComposePin.Origin origin) {
        return target(places, density, dp, fill, origin, 0f, 0f);
    }

    private static LocketComposePin.Target target(LocketLandscapeLayout places, float density, float[] dp,
            boolean fill, LocketComposePin.Origin origin, float measureWidthDp, float measureHeightDp) {
        float[] px = new float[4];
        for (int i = 0; i < 4; i++) {
            px[i] = dp[i] * density;
        }
        int measureW = measureWidthDp > 0f ? Math.round(measureWidthDp * density) : 0;
        int measureH = measureHeightDp > 0f ? Math.round(measureHeightDp * density) : 0;
        return new LocketComposePin.Target(px, fill, origin, Math.round(places.width * density),
                Math.round(places.height * density), measureW, measureH);
    }

    /**
     * Rotation-independent full window bounds {@code {widthDp, heightDp}} using the same
     * measurement basis as {@link #measurePlaces}, or {@code null} when unavailable.
     */
    static float[] windowSizeDp(Activity activity) {
        if (!LocketUiKit.isActivityAlive(activity)) {
            return null;
        }
        Resources resources = activity.getResources();
        DisplayMetrics displayMetrics = resources != null ? resources.getDisplayMetrics() : null;
        if (displayMetrics == null || displayMetrics.density <= 0f || !Float.isFinite(displayMetrics.density)) {
            return null;
        }
        float density = displayMetrics.density;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                WindowManager windowManager = activity.getWindowManager();
                WindowMetrics windowMetrics = windowManager != null ? windowManager.getCurrentWindowMetrics() : null;
                Rect bounds = windowMetrics != null ? windowMetrics.getBounds() : null;
                if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                    return new float[] {bounds.width() / density, bounds.height() / density};
                }
            } catch (RuntimeException ignored) {
                // Fall back to decor bounds or DisplayMetrics when WindowMetrics is unavailable.
            }
        }
        try {
            Window window = activity.getWindow();
            View decor = window != null ? window.getDecorView() : null;
            if (decor != null) {
                int decorWidth = decor.getWidth();
                int decorHeight = decor.getHeight();
                if (decorWidth > 0 && decorHeight > 0) {
                    return new float[] {decorWidth / density, decorHeight / density};
                }
            }
        } catch (RuntimeException ignored) {
            // Fall back to DisplayMetrics when decor bounds are unavailable.
        }
        if (displayMetrics.widthPixels > 0 && displayMetrics.heightPixels > 0) {
            return new float[] {displayMetrics.widthPixels / density, displayMetrics.heightPixels / density};
        }
        return null;
    }

    /** Places for the current window, or {@code null} while Locket's upright layout applies. */
    static LocketLandscapeLayout places(Activity activity) {
        Snapshot snap = snapshot(activity);
        return snap != null ? snap.layout : null;
    }

    private static Snapshot snapshot(Activity activity) {
        if (!LocketUiKit.isActivityAlive(activity) || LocketCompactPreviewScale.isCoverLayout()) {
            return null;
        }
        Resources resources = activity.getResources();
        if (resources == null) {
            return null;
        }
        Configuration configuration = resources.getConfiguration();
        DisplayMetrics metrics = resources.getDisplayMetrics();
        if (configuration == null || metrics == null || metrics.density <= 0f || !Float.isFinite(metrics.density)) {
            return null;
        }
        int rotation = displayRotation(activity);
        int key = Arrays.hashCode(new int[] {configuration.screenWidthDp, configuration.screenHeightDp,
                configuration.densityDpi, rotation, System.identityHashCode(activity)});
        Snapshot current = cached;
        if (current != null && current.key == key) {
            return current;
        }
        LocketLandscapeLayout measured = measurePlaces(activity, metrics.density);
        Snapshot next = new Snapshot(key, measured, metrics.density);
        cached = next;
        return next;
    }

    private static Display resolveDisplay(Activity activity) {
        if (activity == null) {
            return null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                Display display = activity.getDisplay();
                if (display != null) {
                    return display;
                }
            } catch (RuntimeException ignored) {
                // Fall back to WindowManager.getDefaultDisplay() if the activity is not display-attached yet.
            }
        }
        WindowManager windowManager = activity.getWindowManager();
        return windowManager != null ? windowManager.getDefaultDisplay() : null;
    }

    private static int displayRotation(Activity activity) {
        Display display = resolveDisplay(activity);
        return display != null ? display.getRotation() : Surface.ROTATION_0;
    }

    private static LocketLandscapeLayout measurePlaces(Activity activity, float density) {
        if (density <= 0f || !Float.isFinite(density)) {
            return null;
        }
        // Not the view size: Locket is measured before its window is first laid out.
        float width;
        float height;
        float left;
        float top;
        float right;
        float bottom;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowManager windowManager = activity.getWindowManager();
            if (windowManager == null) {
                return null;
            }
            WindowMetrics metrics = windowManager.getCurrentWindowMetrics();
            if (metrics == null || metrics.getBounds() == null) {
                return null;
            }
            WindowInsets windowInsets = metrics.getWindowInsets();
            Insets bars = windowInsets != null
                    ? windowInsets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout())
                    : null;
            width = metrics.getBounds().width();
            height = metrics.getBounds().height();
            left = bars != null ? bars.left : 0f;
            top = bars != null ? bars.top : 0f;
            right = bars != null ? bars.right : 0f;
            bottom = bars != null ? bars.bottom : 0f;
        } else {
            Window window = activity.getWindow();
            View decor = window != null ? window.getDecorView() : null;
            if (decor == null) {
                return null;
            }
            width = decor.getWidth();
            height = decor.getHeight();
            WindowInsets insets = decor.getRootWindowInsets();
            left = insets != null ? insets.getSystemWindowInsetLeft() : 0f;
            top = insets != null ? insets.getSystemWindowInsetTop() : 0f;
            right = insets != null ? insets.getSystemWindowInsetRight() : 0f;
            bottom = insets != null ? insets.getSystemWindowInsetBottom() : 0f;
        }
        if (width <= 0f || height <= 0f) {
            return null;
        }
        return LocketLandscapeLayout.fits(width / density, height / density)
                ? LocketLandscapeLayout.of(width / density, height / density, left / density, top / density,
                        right / density, bottom / density)
                : null;
    }

    /** Lays the screen out again whenever the window is resized or turned around. */
    static void watch(Activity activity) {
        cached = null;
        if (!LocketUiKit.isActivityAlive(activity)) {
            return;
        }
        Window window = activity.getWindow();
        View decor = window != null ? window.getDecorView() : null;
        if (decor == null || Boolean.TRUE.equals(decor.getTag(WATCH_TAG_KEY))) {
            return;
        }
        decor.setTag(WATCH_TAG_KEY, Boolean.TRUE);
        decor.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                windowChanged();
            }
        });
        DisplayManager displays = activity.getSystemService(DisplayManager.class);
        if (displays == null) {
            return;
        }
        DisplayManager.DisplayListener listener = new DisplayManager.DisplayListener() {
            @Override
            public void onDisplayAdded(int displayId) {}

            @Override
            public void onDisplayRemoved(int displayId) {}

            @Override
            public void onDisplayChanged(int displayId) {
                // Turning half way round moves the cutout without resizing anything.
                decor.post(LocketLandscapeScreen::windowChanged);
            }
        };
        AtomicBoolean registered = new AtomicBoolean(false);
        Runnable register = () -> {
            if (registered.compareAndSet(false, true)) {
                try {
                    displays.registerDisplayListener(listener, null);
                } catch (RuntimeException error) {
                    registered.set(false);
                    throw error;
                }
            }
        };
        Runnable unregister = () -> {
            if (registered.compareAndSet(true, false)) {
                displays.unregisterDisplayListener(listener);
            }
        };
        decor.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View view) {
                register.run();
            }

            @Override
            public void onViewDetachedFromWindow(View view) {
                unregister.run();
            }
        });
        if (decor.isAttachedToWindow()) {
            register.run();
        }
    }

    private static void windowChanged() {
        cached = null;
        LocketLandscapeMode.updateOrientation(LocketLandscapeMode.host());
        LocketComposeBridge.notifyWindowChanged();
    }
}
