package me.toidicakhia.extension.locket.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.InputQueue;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import me.toidicakhia.extension.shared.reflect.TestReflect;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

final class LocketSplitPaneTest {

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

    private static final class StubContext extends ContextWrapper {
        Resources resources;

        StubContext() {
            super(null);
        }

        @Override
        public Resources getResources() {
            return resources;
        }
    }

    private static final class StubGradientDrawable extends GradientDrawable {
        float[] radii;

        @Override
        public Drawable mutate() {
            return this;
        }

        @Override
        public float[] getCornerRadii() {
            return radii != null ? radii.clone() : null;
        }

        @Override
        public void setCornerRadii(float[] radii) {
            this.radii = radii != null ? radii.clone() : null;
        }
    }

    private static final class StubColorDrawable extends ColorDrawable {
        int color;

        @Override
        public Drawable mutate() {
            return this;
        }

        @Override
        public int getColor() {
            return color;
        }

        @Override
        public void setColor(int color) {
            this.color = color;
        }
    }

    private static final class StubView extends View {
        Context context;
        Resources resources;
        ViewGroup.LayoutParams layoutParams;
        Drawable background;
        int setBackgroundCalls;
        int setBackgroundColorCalls;
        int lastBackgroundColor;
        Map<Integer, Object> tags;
        View.OnTouchListener touchListener;
        List<View.OnLayoutChangeListener> layoutListeners;
        List<View.OnAttachStateChangeListener> attachListeners;
        int padLeft;
        int padTop;
        int padRight;
        int padBottom;
        int clickCount;
        int dispatchedTouchCount;
        int requestApplyInsetsCount;
        boolean attached;

        StubView() {
            super(null);
        }

        @Override
        public Resources getResources() {
            return resources != null ? resources : (context != null ? context.getResources() : null);
        }

        @Override
        public ViewGroup.LayoutParams getLayoutParams() {
            return layoutParams;
        }

        @Override
        public void setLayoutParams(ViewGroup.LayoutParams params) {
            this.layoutParams = params;
        }

        @Override
        public Drawable getBackground() {
            return background;
        }

        @Override
        public void setBackground(Drawable background) {
            this.setBackgroundCalls++;
            this.background = background;
        }

        @Override
        public void setBackgroundColor(int color) {
            this.setBackgroundColorCalls++;
            this.lastBackgroundColor = color;
            // Mirrors real Android View.setBackgroundColor: mutates an attached ColorDrawable in place.
            if (background instanceof ColorDrawable) {
                ((ColorDrawable) background.mutate()).setColor(color);
            } else {
                StubColorDrawable d = TestReflect.allocateInstance(StubColorDrawable.class);
                d.color = color;
                background = d;
            }
        }

        @Override
        public Object getTag(int key) {
            return tags != null ? tags.get(key) : null;
        }

        @Override
        public void setTag(int key, Object tag) {
            if (tags == null) {
                tags = new HashMap<>();
            }
            if (tag == null) {
                tags.remove(key);
            } else {
                tags.put(key, tag);
            }
        }

        @Override
        public void setPadding(int left, int top, int right, int bottom) {
            this.padLeft = left;
            this.padTop = top;
            this.padRight = right;
            this.padBottom = bottom;
        }

        @Override
        public void setOnTouchListener(View.OnTouchListener listener) {
            this.touchListener = listener;
        }

        @Override
        public boolean performClick() {
            clickCount++;
            return true;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            dispatchedTouchCount++;
            return true;
        }

        @Override
        public boolean isAttachedToWindow() {
            return attached;
        }

        @Override
        public void requestApplyInsets() {
            requestApplyInsetsCount++;
        }

        @Override
        public void addOnLayoutChangeListener(View.OnLayoutChangeListener listener) {
            if (layoutListeners == null) {
                layoutListeners = new ArrayList<>();
            }
            layoutListeners.add(listener);
        }

        @Override
        public void addOnAttachStateChangeListener(View.OnAttachStateChangeListener listener) {
            if (attachListeners == null) {
                attachListeners = new ArrayList<>();
            }
            attachListeners.add(listener);
        }

        @Override
        public void removeOnAttachStateChangeListener(View.OnAttachStateChangeListener listener) {
            if (attachListeners != null) {
                attachListeners.remove(listener);
            }
        }

        @Override
        public boolean post(Runnable action) {
            action.run();
            return true;
        }
    }

    private static final class StubWindow extends Window {
        View decorView;
        WindowManager.LayoutParams attributes;
        Drawable windowBackground;
        int setBackgroundCalls;
        int clearFlagsCalls;
        int addFlagsCalls;
        int setDimAmountCalls;

        StubWindow() {
            super(null);
        }

        @Override public View getDecorView() { return decorView; }
        @Override
        public void clearFlags(int flags) {
            clearFlagsCalls++;
            if (attributes != null) {
                attributes.flags &= ~flags;
            }
        }
        @Override
        public void addFlags(int flags) {
            addFlagsCalls++;
            if (attributes != null) {
                attributes.flags |= flags;
            }
        }
        @Override
        public void setDimAmount(float amount) {
            setDimAmountCalls++;
            if (attributes != null) {
                attributes.dimAmount = amount;
            }
        }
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
        @Override
        public void setBackgroundDrawable(Drawable drawable) {
            setBackgroundCalls++;
            windowBackground = drawable;
            if (decorView instanceof StubView) {
                ((StubView) decorView).background = drawable;
            }
        }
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

    private static final class StubDialog extends Dialog {
        boolean showing;
        Window window;

        StubDialog() {
            super(null);
        }

        @Override
        public boolean isShowing() {
            return showing;
        }

        @Override
        public Window getWindow() {
            return window;
        }
    }

    private static StubContext newContext(int widthDp, int heightDp, float density) {
        Configuration config = TestReflect.allocateInstance(Configuration.class);
        config.screenWidthDp = widthDp;
        config.screenHeightDp = heightDp;

        DisplayMetrics metrics = TestReflect.allocateInstance(DisplayMetrics.class);
        metrics.density = density;
        metrics.widthPixels = Math.round(widthDp * density);
        metrics.heightPixels = Math.round(heightDp * density);

        StubResources res = TestReflect.allocateInstance(StubResources.class);
        res.config = config;
        res.metrics = metrics;

        StubContext ctx = TestReflect.allocateInstance(StubContext.class);
        ctx.resources = res;
        return ctx;
    }

    private static FrameLayout.LayoutParams newFrameParams(int width, int height, int gravity, int topMargin) {
        FrameLayout.LayoutParams lp = TestReflect.allocateInstance(FrameLayout.LayoutParams.class);
        lp.width = width;
        lp.height = height;
        lp.gravity = gravity;
        lp.topMargin = topMargin;
        lp.leftMargin = 0;
        lp.rightMargin = 0;
        return lp;
    }

    private static StubView newView(Context context, ViewGroup.LayoutParams lp) {
        StubView v = TestReflect.allocateInstance(StubView.class);
        v.context = context;
        v.layoutParams = lp;
        v.tags = new HashMap<>();
        v.layoutListeners = new ArrayList<>();
        v.attachListeners = new ArrayList<>();
        return v;
    }

    private static StubGradientDrawable newRoundedBackground(float topRadius) {
        StubGradientDrawable bg = TestReflect.allocateInstance(StubGradientDrawable.class);
        bg.radii = new float[] {topRadius, topRadius, topRadius, topRadius, 0f, 0f, 0f, 0f};
        return bg;
    }

    private static StubColorDrawable newColorDrawable(int color) {
        StubColorDrawable bg = TestReflect.allocateInstance(StubColorDrawable.class);
        bg.color = color;
        return bg;
    }

    private static StubWindow newWindow(View decorView, int flags, float dimAmount, Drawable windowBackground) {
        WindowManager.LayoutParams attrs = TestReflect.allocateInstance(WindowManager.LayoutParams.class);
        attrs.flags = flags;
        attrs.dimAmount = dimAmount;
        StubWindow window = TestReflect.allocateInstance(StubWindow.class);
        window.decorView = decorView;
        window.attributes = attrs;
        window.windowBackground = windowBackground;
        if (decorView instanceof StubView) {
            ((StubView) decorView).background = windowBackground;
        }
        return window;
    }

    private static StubDialog newMasterDialog(boolean showing, View decorView) {
        StubWindow window = TestReflect.allocateInstance(StubWindow.class);
        window.decorView = decorView;
        StubDialog dialog = TestReflect.allocateInstance(StubDialog.class);
        dialog.showing = showing;
        dialog.window = window;
        return dialog;
    }

    /**
     * Mirrors Android {@code FrameLayout.layoutChildren} horizontal placement for LTR parents with
     * zero horizontal padding. Returns {@code [childLeft, childRight]}.
     */
    private static int[] layoutHorizontalInFrame(int parentWidth, FrameLayout.LayoutParams lp) {
        int childWidth = lp.width == ViewGroup.LayoutParams.MATCH_PARENT
                ? Math.max(0, parentWidth - lp.leftMargin - lp.rightMargin)
                : lp.width;
        int gravity = lp.gravity == FrameLayout.LayoutParams.UNSPECIFIED_GRAVITY
                ? (Gravity.TOP | Gravity.LEFT)
                : lp.gravity;
        int childLeft;
        switch (gravity & Gravity.HORIZONTAL_GRAVITY_MASK) {
            case Gravity.CENTER_HORIZONTAL:
                childLeft = ((parentWidth - childWidth) / 2) + lp.leftMargin - lp.rightMargin;
                break;
            case Gravity.RIGHT:
                childLeft = parentWidth - childWidth - lp.rightMargin;
                break;
            case Gravity.LEFT:
            default:
                childLeft = lp.leftMargin;
                break;
        }
        return new int[] {childLeft, childLeft + childWidth};
    }

    private static void assertCenteredWithinSafeArea(int screenWidth, int safeLeft, int safeRight,
            FrameLayout.LayoutParams params) {
        int[] bounds = layoutHorizontalInFrame(screenWidth, params);
        int safeRightEdge = screenWidth - safeRight;
        assertTrue(bounds[0] >= safeLeft,
                "Child left " + bounds[0] + " intrudes into left safe inset " + safeLeft);
        assertTrue(bounds[1] <= safeRightEdge,
                "Child right " + bounds[1] + " exceeds right safe edge " + safeRightEdge);
        int leftGap = bounds[0] - safeLeft;
        int rightGap = safeRightEdge - bounds[1];
        assertTrue(Math.abs(leftGap - rightGap) <= 1,
                "Child should be centered inside safe area [" + safeLeft + ", " + safeRightEdge
                        + "] but laid out at [" + bounds[0] + ", " + bounds[1] + "]");
    }

    @AfterEach
    void tearDown() {
        LocketSplitPane.setMasterDialog(null);
        LocketSplitPane.windowAttributesReaderForTest = null;
    }

    @Test
    void splitsOnlyPhonesHeldSideways() {
        assertTrue(LocketSplitPane.isSplit(914, 411));
        assertTrue(LocketSplitPane.isSplit(640, 360));
        assertTrue(LocketSplitPane.isSplit(560, 559));
        assertFalse(LocketSplitPane.isSplit(411, 914));
        assertFalse(LocketSplitPane.isSplit(540, 320));
        assertFalse(LocketSplitPane.isSplit(1280, 800));
        assertFalse(LocketSplitPane.isSplit(700, 600));
        assertFalse(LocketSplitPane.isActive((Context) null));
        assertFalse(LocketSplitPane.isActive((Configuration) null));
    }

    @Test
    void listKeepsAReadableWidthAndLeavesMostOfTheScreen() {
        assertEquals(329, LocketSplitPane.listWidthPx(914, 1f));
        assertEquals(232, LocketSplitPane.listWidthPx(568, 1f));
        assertEquals(680, LocketSplitPane.listWidthPx(2400, 2f));
        assertEquals(232, LocketSplitPane.listWidthPx(0, 0f));
        assertEquals(1, LocketSplitPane.dividerWidthPx(0f));
        assertEquals(3, LocketSplitPane.dividerWidthPx(3f));
    }

    @Test
    void standaloneSheetDoesNotSplitWhenNoMasterIsShowing() {
        assertFalse(LocketSplitPane.shouldSplit(true, false, false));
        assertTrue(LocketSplitPane.shouldSplit(true, true, false));
        assertTrue(LocketSplitPane.shouldSplit(true, false, true));
        assertFalse(LocketSplitPane.shouldSplit(false, true, true));

        StubContext landscape = newContext(914, 411, 3f);
        StubView backdrop = newView(landscape, null);
        FrameLayout.LayoutParams params = newFrameParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM, 96);
        StubView sheet = newView(landscape, params);
        sheet.background = newRoundedBackground(72f);

        // No master dialog set -> standalone sheet stays normal bottom sheet.
        assertFalse(LocketSplitPane.apply(backdrop, sheet, 110, 0, 126, 63, 0, 30, 0, 60));
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, params.width);
        assertEquals(0, params.leftMargin);
        assertNull(backdrop.touchListener);

        // Non-showing master dialog -> standalone sheet still stays normal bottom sheet.
        StubDialog hiddenMaster = newMasterDialog(false, newView(landscape, null));
        LocketSplitPane.setMasterDialog(hiddenMaster);
        assertFalse(LocketSplitPane.hasShowingMaster());
        assertFalse(LocketSplitPane.apply(backdrop, sheet, 110, 0, 126, 63, 0, 30, 0, 60));

        // Standalone sheet on wide landscape phone still gets tablet-max-width cap centered inside safe area.
        assertTrue(LocketBottomSheetChrome.applyTabletMaxWidth(sheet, 110, 126));
        int screenWidthPx = landscape.getResources().getDisplayMetrics().widthPixels;
        int cappedWidth = Math.round(640 * 3f);
        int expectedLeftMargin = 110 + ((screenWidthPx - 110 - 126 - cappedWidth) / 2);
        assertEquals(cappedWidth, params.width);
        assertEquals(Gravity.BOTTOM | Gravity.LEFT, params.gravity);
        assertEquals(expectedLeftMargin, params.leftMargin);
        assertEquals(0, params.rightMargin);
        assertCenteredWithinSafeArea(screenWidthPx, 110, 126, params);
        // Compact landscape top margin caps 48dp -> 10dp when heightDp < 520.
        assertEquals(Math.round(10 * 3f), LocketBottomSheetChrome.effectiveTopMarginPx(backdrop, Math.round(48 * 3f)));
    }

    @Test
    void standaloneSheetClampsToSafeAreaOnMediumWideLandscapePhone() {
        // 650dp wide at 2x = 1300px; cap is 640dp = 1280px, but with 100px + 120px insets usable is 1080px.
        StubContext landscape = newContext(650, 360, 2f);
        FrameLayout.LayoutParams params = newFrameParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM, 64);
        StubView sheet = newView(landscape, params);

        assertTrue(LocketBottomSheetChrome.applyTabletMaxWidth(sheet, 100, 120));
        assertEquals(1080, params.width);
        assertEquals(Gravity.BOTTOM | Gravity.LEFT, params.gravity);
        assertEquals(100, params.leftMargin);
        assertEquals(0, params.rightMargin);
        assertArrayEquals(new int[] {100, 1180}, layoutHorizontalInFrame(1300, params));
        assertCenteredWithinSafeArea(1300, 100, 120, params);
    }

    @Test
    void cappedSheetsStayStrictlyInsideAsymmetricCutoutSafeAreaForChromeAndComponents() {
        // Confirm our FrameLayout.onLayout helper reproduces the CENTER_HORIZONTAL margin-shift bug:
        // on 1300px with 100px left / 120px right insets, CENTER_HORIZONTAL lays out 1080px at [90, 1170].
        FrameLayout.LayoutParams buggyCenter = newFrameParams(
                1080, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0);
        buggyCenter.leftMargin = 100;
        buggyCenter.rightMargin = 120;
        assertArrayEquals(new int[] {90, 1170}, layoutHorizontalInFrame(1300, buggyCenter));

        int[][] asymmetricCases = {
            // {widthDp, heightDp, densityInt, leftInset, rightInset}
            {650, 360, 2, 100, 120}, // 1300px: usable = 1080px < both 640dp (1280) and 560dp (1120) caps
            {800, 411, 3, 132, 0},   // 2400px: left display cutout only
            {800, 411, 3, 0, 132},   // 2400px: right display cutout only
        };
        for (int[] c : asymmetricCases) {
            int widthDp = c[0];
            int heightDp = c[1];
            float density = c[2];
            int safeLeft = c[3];
            int safeRight = c[4];
            int screenWidth = Math.round(widthDp * density);
            int usableWidth = screenWidth - safeLeft - safeRight;
            StubContext ctx = newContext(widthDp, heightDp, density);
            StubView host = newView(ctx, null);

            // 1. LocketBottomSheetChrome.applyTabletMaxWidth
            FrameLayout.LayoutParams chromeLp = newFrameParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM, 0);
            StubView chromeSheet = newView(ctx, chromeLp);
            assertTrue(LocketBottomSheetChrome.applyTabletMaxWidth(chromeSheet, safeLeft, safeRight));
            int expectedChromeW = Math.min(usableWidth, Math.round(640 * density));
            assertEquals(expectedChromeW, chromeLp.width);
            assertEquals(Gravity.BOTTOM | Gravity.LEFT, chromeLp.gravity);
            assertEquals(safeLeft + (usableWidth - expectedChromeW) / 2, chromeLp.leftMargin);
            assertEquals(0, chromeLp.rightMargin);
            assertCenteredWithinSafeArea(screenWidth, safeLeft, safeRight, chromeLp);

            // 2. LocketSheetComponents.applyResponsiveSheetLayout
            FrameLayout.LayoutParams compLp = newFrameParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM, 0);
            StubView compSheet = newView(ctx, compLp);
            assertTrue(LocketSheetComponents.applyResponsiveSheetLayout(host, compSheet, safeLeft, safeRight));
            int expectedCompW = Math.min(usableWidth, Math.round(560 * density));
            assertEquals(expectedCompW, compLp.width);
            assertEquals(Gravity.BOTTOM | Gravity.LEFT, compLp.gravity);
            assertEquals(safeLeft + (usableWidth - expectedCompW) / 2, compLp.leftMargin);
            assertEquals(0, compLp.rightMargin);
            assertCenteredWithinSafeArea(screenWidth, safeLeft, safeRight, compLp);
        }

        // 1-arg applyTabletMaxWidth delegates to (0, 0) and centers cleanly on 2400px wide window.
        StubContext wideCtx = newContext(800, 411, 3f);
        FrameLayout.LayoutParams oneArgLp = newFrameParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM, 0);
        StubView oneArgSheet = newView(wideCtx, oneArgLp);
        LocketBottomSheetChrome.applyTabletMaxWidth(oneArgSheet);
        assertEquals(1920, oneArgLp.width);
        assertEquals(Gravity.BOTTOM | Gravity.LEFT, oneArgLp.gravity);
        assertEquals(240, oneArgLp.leftMargin);
        assertEquals(0, oneArgLp.rightMargin);
        assertArrayEquals(new int[] {240, 2160}, layoutHorizontalInFrame(2400, oneArgLp));

        // 600dp threshold with asymmetric cutout in LocketSheetComponents stays inside [132, 1200].
        StubContext thresholdCtx = newContext(600, 360, 2f);
        StubView thresholdHost = newView(thresholdCtx, null);
        FrameLayout.LayoutParams thresholdLp = newFrameParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM, 0);
        StubView thresholdSheet = newView(thresholdCtx, thresholdLp);
        assertTrue(LocketSheetComponents.applyResponsiveSheetLayout(thresholdHost, thresholdSheet, 132, 0));
        assertEquals(1068, thresholdLp.width);
        assertArrayEquals(new int[] {132, 1200}, layoutHorizontalInFrame(1200, thresholdLp));
        assertCenteredWithinSafeArea(1200, 132, 0, thresholdLp);

        // Rotating from wide back to narrow portrait restores MATCH_PARENT + CENTER_HORIZONTAL + 0 margins.
        StubResources res = (StubResources) wideCtx.getResources();
        res.config.screenWidthDp = 411;
        res.config.screenHeightDp = 914;
        res.metrics.widthPixels = Math.round(411 * 3f);
        res.metrics.heightPixels = Math.round(914 * 3f);

        assertFalse(LocketBottomSheetChrome.applyTabletMaxWidth(oneArgSheet, 0, 0));
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, oneArgLp.width);
        assertEquals(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, oneArgLp.gravity);
        assertEquals(0, oneArgLp.leftMargin);
        assertEquals(0, oneArgLp.rightMargin);
        assertArrayEquals(new int[] {0, 1233}, layoutHorizontalInFrame(1233, oneArgLp));

        StubView narrowHost = newView(wideCtx, null);
        FrameLayout.LayoutParams compNarrowLp = newFrameParams(
                1680, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.LEFT, 0);
        compNarrowLp.leftMargin = 426;
        StubView compNarrowSheet = newView(wideCtx, compNarrowLp);
        assertFalse(LocketSheetComponents.applyResponsiveSheetLayout(narrowHost, compNarrowSheet, 0, 0));
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, compNarrowLp.width);
        assertEquals(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, compNarrowLp.gravity);
        assertEquals(0, compNarrowLp.leftMargin);
        assertEquals(0, compNarrowLp.rightMargin);
        assertArrayEquals(new int[] {0, 1233}, layoutHorizontalInFrame(1233, compNarrowLp));
    }

    @Test
    void masterListPaneAndChildSheetAlignExactlyAcrossCutoutsAndFlips() {
        float density = 3f;
        StubContext landscape = newContext(914, 411, density);
        int totalWidthPx = landscape.getResources().getDisplayMetrics().widthPixels;

        StubView masterBackdrop = newView(landscape, null);
        FrameLayout.LayoutParams masterParams = newFrameParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.BOTTOM, 144);
        StubView masterSheet = newView(landscape, masterParams);
        ViewGroup.LayoutParams listParams = TestReflect.allocateInstance(ViewGroup.LayoutParams.class);
        listParams.width = LocketSplitPane.listWidthPx(totalWidthPx, density); // stale full-width initial size
        StubView listPane = newView(landscape, listParams);
        LocketSplitPane.markMaster(masterSheet, listPane);

        StubDialog masterDialog = newMasterDialog(true, masterBackdrop);
        LocketSplitPane.setMasterDialog(masterDialog);

        StubView childBackdrop = newView(landscape, null);
        FrameLayout.LayoutParams childParams = newFrameParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM, 144);
        StubView childSheet = newView(landscape, childParams);
        childSheet.background = newRoundedBackground(84f);

        // Case 1: Asymmetric left display cutout (110px) + right 3-button nav bar (126px).
        int leftCutout = 110;
        int rightNav = 126;
        assertTrue(LocketSplitPane.apply(masterBackdrop, masterSheet, leftCutout, 0, rightNav, 0, 0, 0, 0, 0));
        assertTrue(LocketSplitPane.apply(childBackdrop, childSheet, leftCutout, 0, rightNav, 0, 0, 0, 0, 0));

        int expectedListWidth = LocketSplitPane.listWidthPx(totalWidthPx - leftCutout - rightNav, density);
        int dividerPx = LocketSplitPane.dividerWidthPx(density);
        assertEquals(expectedListWidth, listParams.width);
        assertEquals(leftCutout, masterSheet.padLeft);
        assertEquals(rightNav, masterSheet.padRight);
        assertEquals(leftCutout + expectedListWidth + dividerPx, childParams.leftMargin);
        assertEquals(0, childSheet.padLeft);
        assertEquals(rightNav, childSheet.padRight);
        assertFalse(LocketBottomSheetChrome.applyTabletMaxWidth(childSheet, leftCutout, rightNav));

        // Case 2: 180-degree landscape flip (gesture bar on bottom, cutout moved to right edge).
        assertTrue(LocketSplitPane.apply(masterBackdrop, masterSheet, 0, 0, 110, 63, 0, 0, 0, 0));
        assertTrue(LocketSplitPane.apply(childBackdrop, childSheet, 0, 0, 110, 63, 0, 0, 0, 0));

        int flippedListWidth = LocketSplitPane.listWidthPx(totalWidthPx - 110, density);
        assertEquals(flippedListWidth, listParams.width);
        assertEquals(0, masterSheet.padLeft);
        assertEquals(flippedListWidth + dividerPx, childParams.leftMargin);
        assertEquals(63, childSheet.padBottom);
    }

    @Test
    void rotationToPortraitRestoresOriginalSheetLayoutCornersAndClearsTouchListener() {
        StubContext ctx = newContext(914, 411, 3f);
        StubDialog masterDialog = newMasterDialog(true, newView(ctx, null));
        LocketSplitPane.setMasterDialog(masterDialog);

        StubView backdrop = newView(ctx, null);
        FrameLayout.LayoutParams params = newFrameParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM, 144);
        StubView sheet = newView(ctx, params);
        StubGradientDrawable bg = newRoundedBackground(84f);
        sheet.background = bg;

        assertTrue(LocketSplitPane.apply(backdrop, sheet, 90, 0, 0, 60, 0, 0, 0, 0));
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, params.height);
        assertEquals(Gravity.TOP | Gravity.LEFT, params.gravity);
        assertArrayEquals(new float[8], bg.radii);
        assertNotNull(backdrop.touchListener);

        // Rotate to portrait.
        StubResources res = (StubResources) ctx.getResources();
        res.config.screenWidthDp = 411;
        res.config.screenHeightDp = 914;
        res.metrics.widthPixels = Math.round(411 * 3f);
        res.metrics.heightPixels = Math.round(914 * 3f);

        assertFalse(LocketSplitPane.apply(backdrop, sheet, 0, 72, 0, 60, 0, 0, 0, 0));
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, params.width);
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, params.height);
        assertEquals(Gravity.BOTTOM, params.gravity);
        assertEquals(144, params.topMargin);
        assertEquals(0, params.leftMargin);
        assertEquals(0, params.rightMargin);
        assertArrayEquals(new float[] {84f, 84f, 84f, 84f, 0f, 0f, 0f, 0f}, bg.radii);
        assertNull(backdrop.touchListener);
    }

    @Test
    void listTouchesForwardsOnlyLeftPaneGesturesAndGuardsNullDecor() {
        StubContext landscape = newContext(914, 411, 2f);
        StubView masterDecor = newView(landscape, null);
        StubDialog masterDialog = newMasterDialog(true, masterDecor);
        LocketSplitPane.setMasterDialog(masterDialog);

        StubView backdrop = newView(landscape, null);
        FrameLayout.LayoutParams params = newFrameParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM, 64);
        StubView sheet = newView(landscape, params);
        assertTrue(LocketSplitPane.apply(backdrop, sheet, 40, 0, 0, 0, 0, 0, 0, 0));

        LocketSplitPane.ListTouches listener = (LocketSplitPane.ListTouches) backdrop.touchListener;
        assertNotNull(listener);
        int limit = params.leftMargin;
        assertEquals(limit, listener.leftPaneLimitPx());

        // Re-applying split (e.g. IME opens) keeps the same ListTouches instance and updates its fallback limit.
        assertTrue(LocketSplitPane.apply(backdrop, sheet, 40, 0, 0, 400, 0, 0, 0, 0));
        assertSame(listener, backdrop.touchListener);

        // 1. Touch in right pane (x >= limit) is NOT forwarded.
        assertFalse(listener.handleTouch(backdrop, MotionEvent.ACTION_DOWN, limit + 20f, 100f, null));
        assertFalse(listener.handleTouch(backdrop, MotionEvent.ACTION_UP, limit + 20f, 100f, null));
        assertEquals(0, masterDecor.dispatchedTouchCount);
        assertEquals(0, backdrop.clickCount);

        // 2. Tap in left pane forwards DOWN + UP and triggers backdrop.performClick().
        assertTrue(listener.handleTouch(backdrop, MotionEvent.ACTION_DOWN, 100f, 200f, null));
        assertTrue(listener.handleTouch(backdrop, MotionEvent.ACTION_UP, 102f, 201f, null));
        assertEquals(2, masterDecor.dispatchedTouchCount);
        assertEquals(1, backdrop.clickCount);

        // 3. Scroll in left pane forwards DOWN + MOVE + UP without closing child sheet.
        assertTrue(listener.handleTouch(backdrop, MotionEvent.ACTION_DOWN, 100f, 400f, null));
        assertTrue(listener.handleTouch(backdrop, MotionEvent.ACTION_MOVE, 100f, 250f, null));
        assertTrue(listener.handleTouch(backdrop, MotionEvent.ACTION_UP, 100f, 200f, null));
        assertEquals(5, masterDecor.dispatchedTouchCount);
        assertEquals(1, backdrop.clickCount);

        // 4. Drag starting in left pane and crossing into right pane finishes forwarding cleanly without click.
        assertTrue(listener.handleTouch(backdrop, MotionEvent.ACTION_DOWN, 100f, 200f, null));
        assertTrue(listener.handleTouch(backdrop, MotionEvent.ACTION_MOVE, limit + 80f, 200f, null));
        assertTrue(listener.handleTouch(backdrop, MotionEvent.ACTION_UP, limit + 80f, 200f, null));
        assertEquals(8, masterDecor.dispatchedTouchCount);
        assertEquals(1, backdrop.clickCount);

        // 5. Null decorView / null window / dismissed master never throw.
        ((StubWindow) masterDialog.window).decorView = null;
        assertFalse(listener.handleTouch(backdrop, MotionEvent.ACTION_DOWN, 50f, 50f, null));
        masterDialog.window = null;
        assertFalse(listener.handleTouch(backdrop, MotionEvent.ACTION_DOWN, 50f, 50f, null));
        masterDialog.showing = false;
        assertFalse(listener.handleTouch(backdrop, MotionEvent.ACTION_DOWN, 50f, 50f, null));
        assertDoesNotThrow(() -> listener.onTouch(null, null));
        assertDoesNotThrow(() -> listener.onTouch(backdrop, null));
    }

    @Test
    void resizeAndAttachHelpersReapplyInsetsWithoutDuplicatingListeners() {
        StubContext ctx = newContext(411, 914, 3f);
        StubView backdrop = newView(ctx, null);
        backdrop.attached = false;

        LocketSplitPane.requestApplyInsetsWhenAttached(backdrop);
        assertEquals(0, backdrop.requestApplyInsetsCount);
        assertEquals(1, backdrop.attachListeners.size());

        // Simulating window attach dispatches requestApplyInsets and unregisters the one-shot listener.
        backdrop.attached = true;
        backdrop.attachListeners.get(0).onViewAttachedToWindow(backdrop);
        assertEquals(1, backdrop.requestApplyInsetsCount);
        assertTrue(backdrop.attachListeners.isEmpty());

        // Already-attached view requests insets immediately.
        LocketSplitPane.requestApplyInsetsWhenAttached(backdrop);
        assertEquals(2, backdrop.requestApplyInsetsCount);

        // Resize listener installs once and triggers requestApplyInsets only when existing size changes.
        LocketSplitPane.attachInsetsReapplyOnResize(backdrop);
        LocketSplitPane.attachInsetsReapplyOnResize(backdrop);
        assertEquals(1, backdrop.layoutListeners.size());

        View.OnLayoutChangeListener resize = backdrop.layoutListeners.get(0);
        // First layout (old size 0x0) does not re-request.
        resize.onLayoutChange(backdrop, 0, 0, 1080, 2400, 0, 0, 0, 0);
        assertEquals(2, backdrop.requestApplyInsetsCount);
        // Same size does not re-request.
        resize.onLayoutChange(backdrop, 0, 0, 1080, 2400, 0, 0, 1080, 2400);
        assertEquals(2, backdrop.requestApplyInsetsCount);
        // Rotation (1080x2400 -> 2400x1080) re-requests insets.
        resize.onLayoutChange(backdrop, 0, 0, 2400, 1080, 0, 0, 1080, 2400);
        assertEquals(3, backdrop.requestApplyInsetsCount);
    }

    @Test
    void childSplitClearsBackdropScrimWindowDimAndWindowBackdropThenRestoresOnPortrait() {
        LocketSplitPane.windowAttributesReaderForTest =
                w -> w instanceof StubWindow ? ((StubWindow) w).attributes : null;
        StubContext ctx = newContext(914, 411, 3f);
        StubDialog masterDialog = newMasterDialog(true, newView(ctx, null));
        LocketSplitPane.setMasterDialog(masterDialog);

        StubColorDrawable origBackdropScrim = newColorDrawable(0xB3000000);
        StubView backdrop = newView(ctx, null);
        backdrop.background = origBackdropScrim;

        FrameLayout.LayoutParams params = newFrameParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM, 96);
        StubView sheet = newView(ctx, params);
        StubGradientDrawable sheetBg = newRoundedBackground(72f);
        sheet.background = sheetBg;

        StubView childDecor = newView(ctx, null);
        StubColorDrawable origWindowBackdrop = newColorDrawable(LocketTheme.COLOR_BACKDROP);
        StubWindow childWindow = newWindow(
                childDecor, WindowManager.LayoutParams.FLAG_DIM_BEHIND, 0.68f, origWindowBackdrop);

        assertTrue(LocketSplitPane.shouldSplit(sheet));

        // 1. Entering split-pane clears backdrop scrim, window backdrop, FLAG_DIM_BEHIND, and dimAmount.
        assertTrue(LocketSplitPane.apply(childWindow, backdrop, sheet, 90, 0, 0, 60, 0, 0, 0, 0));
        assertTrue(backdrop.background instanceof ColorDrawable);
        assertEquals(Color.TRANSPARENT, ((ColorDrawable) backdrop.background).getColor());
        // Original saved scrim drawable must NOT have been mutated in place.
        assertEquals(0xB3000000, origBackdropScrim.color);
        assertEquals(0, childWindow.attributes.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        assertEquals(0f, childWindow.attributes.dimAmount);
        assertNotSame(origWindowBackdrop, childWindow.windowBackground);
        assertTrue(childWindow.windowBackground instanceof ColorDrawable);
        assertSame(childWindow.windowBackground, childDecor.background);
        assertEquals(1, childWindow.clearFlagsCalls);
        assertEquals(1, childWindow.setDimAmountCalls);
        assertEquals(1, childWindow.setBackgroundCalls);

        // 2. Repeated split-pane inset pass (e.g. IME opens) is idempotent without redundant mutations.
        int bgColorCallsAfterFirst = backdrop.setBackgroundColorCalls;
        assertTrue(LocketSplitPane.apply(childWindow, backdrop, sheet, 90, 0, 0, 420, 0, 0, 0, 0));
        assertEquals(bgColorCallsAfterFirst, backdrop.setBackgroundColorCalls);
        assertEquals(1, childWindow.clearFlagsCalls);
        assertEquals(1, childWindow.setDimAmountCalls);
        assertEquals(1, childWindow.setBackgroundCalls);

        // 3. If window background is re-applied while still in split mode (e.g. onStart), next pass clears it again.
        StubColorDrawable reappliedWindowBackdrop = newColorDrawable(LocketTheme.COLOR_BACKDROP);
        childWindow.setBackgroundDrawable(reappliedWindowBackdrop);
        assertTrue(LocketSplitPane.apply(childWindow, backdrop, sheet, 90, 0, 0, 60, 0, 0, 0, 0));
        assertNotSame(reappliedWindowBackdrop, childWindow.windowBackground);
        assertTrue(childWindow.windowBackground instanceof ColorDrawable);
        assertEquals(LocketTheme.COLOR_BACKDROP, origWindowBackdrop.color);

        // 4. Rotating back to portrait restores backdrop scrim, window backdrop, FLAG_DIM_BEHIND, and dimAmount.
        StubResources res = (StubResources) ctx.getResources();
        res.config.screenWidthDp = 411;
        res.config.screenHeightDp = 914;
        res.metrics.widthPixels = Math.round(411 * 3f);
        res.metrics.heightPixels = Math.round(914 * 3f);
        assertFalse(LocketSplitPane.shouldSplit(sheet));

        assertFalse(LocketSplitPane.apply(childWindow, backdrop, sheet, 0, 72, 0, 60, 0, 0, 0, 0));
        assertSame(origBackdropScrim, backdrop.background);
        assertEquals(0xB3000000, origBackdropScrim.color);
        assertSame(origWindowBackdrop, childWindow.windowBackground);
        assertSame(origWindowBackdrop, childDecor.background);
        assertEquals(LocketTheme.COLOR_BACKDROP, origWindowBackdrop.color);
        assertEquals(WindowManager.LayoutParams.FLAG_DIM_BEHIND,
                childWindow.attributes.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        assertEquals(0.68f, childWindow.attributes.dimAmount);
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, params.height);
        assertArrayEquals(new float[] {72f, 72f, 72f, 72f, 0f, 0f, 0f, 0f}, sheetBg.radii);

        // 5. Rotating back to landscape a second time clears scrim/dim again cleanly, then restores again.
        res.config.screenWidthDp = 914;
        res.config.screenHeightDp = 411;
        res.metrics.widthPixels = Math.round(914 * 3f);
        res.metrics.heightPixels = Math.round(411 * 3f);
        assertTrue(LocketSplitPane.apply(childWindow, backdrop, sheet, 90, 0, 0, 60, 0, 0, 0, 0));
        assertEquals(Color.TRANSPARENT, ((ColorDrawable) backdrop.background).getColor());
        assertEquals(0, childWindow.attributes.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        assertEquals(0f, childWindow.attributes.dimAmount);
        assertNotSame(origWindowBackdrop, childWindow.windowBackground);
        assertTrue(childWindow.windowBackground instanceof ColorDrawable);

        res.config.screenWidthDp = 411;
        res.config.screenHeightDp = 914;
        res.metrics.widthPixels = Math.round(411 * 3f);
        res.metrics.heightPixels = Math.round(914 * 3f);
        assertFalse(LocketSplitPane.apply(childWindow, backdrop, sheet, 0, 72, 0, 60, 0, 0, 0, 0));
        assertSame(origBackdropScrim, backdrop.background);
        assertEquals(0xB3000000, origBackdropScrim.color);
        assertSame(origWindowBackdrop, childWindow.windowBackground);
        assertEquals(WindowManager.LayoutParams.FLAG_DIM_BEHIND,
                childWindow.attributes.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        assertEquals(0.68f, childWindow.attributes.dimAmount);
    }

    @Test
    void childSplitPreservesUnsetDimBehindFlagAndMasterSheetKeepsItsBackdropAndWindowDim() {
        LocketSplitPane.windowAttributesReaderForTest =
                w -> w instanceof StubWindow ? ((StubWindow) w).attributes : null;
        StubContext ctx = newContext(914, 411, 3f);
        StubDialog masterDialog = newMasterDialog(true, newView(ctx, null));
        LocketSplitPane.setMasterDialog(masterDialog);

        // Master sheet keeps its backdrop and window dim completely untouched.
        StubColorDrawable masterBackdropBg = newColorDrawable(LocketTheme.COLOR_BACKDROP);
        StubView masterBackdrop = newView(ctx, null);
        masterBackdrop.background = masterBackdropBg;
        FrameLayout.LayoutParams masterParams = newFrameParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.BOTTOM, 96);
        StubView masterSheet = newView(ctx, masterParams);
        LocketSplitPane.markMaster(masterSheet);
        StubView masterDecor = newView(ctx, null);
        StubColorDrawable masterWindowBg = newColorDrawable(LocketTheme.COLOR_BACKDROP);
        StubWindow masterWindow = newWindow(
                masterDecor, WindowManager.LayoutParams.FLAG_DIM_BEHIND, 0.6f, masterWindowBg);

        assertTrue(LocketSplitPane.apply(masterWindow, masterBackdrop, masterSheet, 90, 0, 0, 60, 0, 0, 0, 0));
        assertSame(masterBackdropBg, masterBackdrop.background);
        assertEquals(LocketTheme.COLOR_BACKDROP, masterBackdropBg.color);
        assertSame(masterWindowBg, masterWindow.windowBackground);
        assertEquals(WindowManager.LayoutParams.FLAG_DIM_BEHIND,
                masterWindow.attributes.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        assertEquals(0.6f, masterWindow.attributes.dimAmount);
        assertEquals(0, masterWindow.clearFlagsCalls);
        assertEquals(0, masterWindow.setDimAmountCalls);
        assertEquals(0, masterWindow.setBackgroundCalls);

        // Child window with FLAG_DIM_BEHIND initially OFF and transparent window bg (LocketBottomSheetChrome style).
        StubColorDrawable childBackdropBg = newColorDrawable(0x99000000);
        StubView childBackdrop = newView(ctx, null);
        childBackdrop.background = childBackdropBg;
        FrameLayout.LayoutParams childParams = newFrameParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM, 96);
        StubView childSheet = newView(ctx, childParams);
        StubView childDecor = newView(ctx, null);
        StubColorDrawable transparentWinBg = newColorDrawable(Color.TRANSPARENT);
        StubWindow childWindow = newWindow(childDecor, 0, 1.0f, transparentWinBg);

        assertTrue(LocketSplitPane.apply(childWindow, childBackdrop, childSheet, 90, 0, 0, 60, 0, 0, 0, 0));
        assertEquals(Color.TRANSPARENT, ((ColorDrawable) childBackdrop.background).getColor());
        assertEquals(0, childWindow.clearFlagsCalls);
        assertEquals(0f, childWindow.attributes.dimAmount);
        assertEquals(0, childWindow.setBackgroundCalls);

        // Rotating to portrait restores dimAmount without turning on FLAG_DIM_BEHIND.
        StubResources res = (StubResources) ctx.getResources();
        res.config.screenWidthDp = 411;
        res.config.screenHeightDp = 914;
        res.metrics.widthPixels = Math.round(411 * 3f);
        res.metrics.heightPixels = Math.round(914 * 3f);

        assertFalse(LocketSplitPane.apply(childWindow, childBackdrop, childSheet, 0, 72, 0, 60, 0, 0, 0, 0));
        assertSame(childBackdropBg, childBackdrop.background);
        assertEquals(0x99000000, childBackdropBg.color);
        assertEquals(0, childWindow.attributes.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        assertEquals(0, childWindow.addFlagsCalls);
        assertEquals(1.0f, childWindow.attributes.dimAmount);
        assertEquals(0, childWindow.setBackgroundCalls);

        // Master restore also leaves master backdrop and window dim untouched.
        assertFalse(LocketSplitPane.apply(masterWindow, masterBackdrop, masterSheet, 0, 72, 0, 60, 0, 0, 0, 0));
        assertSame(masterBackdropBg, masterBackdrop.background);
        assertSame(masterWindowBg, masterWindow.windowBackground);
        assertEquals(0, masterWindow.setBackgroundCalls);
        assertEquals(0, masterWindow.addFlagsCalls);
    }

    @Test
    void childSplitHandlesNullWindowNullDecorAndNullAttributesSafely() {
        StubContext ctx = newContext(914, 411, 3f);
        StubDialog masterDialog = newMasterDialog(true, newView(ctx, null));
        LocketSplitPane.setMasterDialog(masterDialog);

        StubView backdrop = newView(ctx, null);
        backdrop.background = newColorDrawable(0xB3000000);
        FrameLayout.LayoutParams params = newFrameParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM, 96);
        StubView sheet = newView(ctx, params);

        StubWindow bareWindow = TestReflect.allocateInstance(StubWindow.class);
        assertDoesNotThrow(() -> assertTrue(
                LocketSplitPane.apply(bareWindow, backdrop, sheet, 90, 0, 0, 60, 0, 0, 0, 0)));
        assertEquals(Color.TRANSPARENT, ((ColorDrawable) backdrop.background).getColor());

        StubResources res = (StubResources) ctx.getResources();
        res.config.screenWidthDp = 411;
        res.config.screenHeightDp = 914;
        res.metrics.widthPixels = Math.round(411 * 3f);
        res.metrics.heightPixels = Math.round(914 * 3f);
        assertDoesNotThrow(() -> assertFalse(
                LocketSplitPane.apply(bareWindow, backdrop, sheet, 0, 72, 0, 60, 0, 0, 0, 0)));
        assertEquals(0xB3000000, ((ColorDrawable) backdrop.background).getColor());
    }
}
