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
// Puts Locket Extra's list and the sheet opened from it side by side when the phone is sideways.

package me.toidicakhia.extension.locket.ui;

import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import java.lang.ref.WeakReference;

/**
 * Two panes for every Locket Extra sheet on a phone held sideways. The list ({@link #markMaster})
 * covers the screen with its own two panes, and any other sheet opened while the master dialog is
 * showing takes the right one, so the list stays visible and usable. Standalone sheets (when no
 * master dialog is showing), portrait, and tablets keep the normal bottom sheets.
 */
public final class LocketSplitPane {

    private static final int MIN_WIDTH_DP = 560;
    /** Taller windows are tablets, where a centered sheet already leaves room around it. */
    private static final int MAX_HEIGHT_DP = 600;
    private static final float LIST_SHARE = 0.36f;
    private static final int MIN_LIST_DP = 232;
    private static final int MAX_LIST_DP = 340;
    private static final int DEFAULT_TOUCH_SLOP_PX = 8;
    private static final int KEY_MASTER = 0x5F170011;
    private static final int KEY_ORIGINAL = 0x5F170012;
    private static final int KEY_LIST_PANE = 0x5F170013;
    private static final int KEY_TOUCH_LISTENER = 0x5F170014;
    private static final int KEY_RESIZE_LISTENER = 0x5F170015;

    interface WindowAttributesReader {
        WindowManager.LayoutParams read(Window window);
    }

    private static WeakReference<Dialog> master = new WeakReference<>(null);
    static WindowAttributesReader windowAttributesReaderForTest;

    /** Layout of a sheet before it became a pane, to put back when the phone is upright again. */
    private static final class Original {
        final int width;
        final int height;
        final int gravity;
        final int topMargin;
        final int leftMargin;
        final int rightMargin;
        final float[] corners;
        final boolean childPane;
        final Drawable backdropBackground;
        boolean savedWindowState;
        Drawable windowBackground;
        Drawable appliedTransparentWindowBg;
        boolean clearedWindowBackground;
        boolean hasWindowDim;
        boolean hadDimBehind;
        float dimAmount;

        Original(FrameLayout.LayoutParams params, float[] corners, boolean childPane, Drawable backdropBackground) {
            width = params.width;
            height = params.height;
            gravity = params.gravity;
            topMargin = params.topMargin;
            leftMargin = params.leftMargin;
            rightMargin = params.rightMargin;
            this.corners = corners;
            this.childPane = childPane;
            this.backdropBackground = backdropBackground;
        }
    }

    private LocketSplitPane() {}

    public static boolean isActive(Context context) {
        if (context == null) {
            return false;
        }
        Resources resources = context.getResources();
        if (resources == null) {
            return false;
        }
        return isActive(resources.getConfiguration());
    }

    public static boolean isActive(Configuration config) {
        return config != null && isSplit(config.screenWidthDp, config.screenHeightDp);
    }

    private static boolean isActiveForView(View view) {
        if (view == null) {
            return false;
        }
        Resources resources = view.getResources();
        if (resources != null) {
            return isActive(resources.getConfiguration());
        }
        return isActive(view.getContext());
    }

    static boolean isSplit(int widthDp, int heightDp) {
        return widthDp >= MIN_WIDTH_DP && widthDp > heightDp && heightDp < MAX_HEIGHT_DP;
    }

    /** Width of the list pane, without the screen edge inset that is added to it. */
    public static int listWidthPx(int usableWidthPx, float density) {
        float safeDensity = density > 0f ? density : 1f;
        int safeUsable = Math.max(0, usableWidthPx);
        int wanted = Math.round(safeUsable * LIST_SHARE);
        return Math.max(Math.round(MIN_LIST_DP * safeDensity), Math.min(Math.round(MAX_LIST_DP * safeDensity), wanted));
    }

    /** Width of the 1dp vertical divider separating the list pane and the right pane. */
    public static int dividerWidthPx(float density) {
        float safeDensity = density > 0f ? density : 1f;
        return Math.max(1, Math.round(safeDensity));
    }

    static int usableWidthPx(int totalWidthPx, int leftInset, int rightInset) {
        return Math.max(0, totalWidthPx - Math.max(0, leftInset) - Math.max(0, rightInset));
    }

    /** Left edge of the right pane, aligned directly past the master list pane and its 1dp divider. */
    static int rightPaneOffsetPx(int totalWidthPx, float density, int leftInset, int rightInset) {
        int safeLeft = Math.max(0, leftInset);
        int usable = usableWidthPx(totalWidthPx, safeLeft, rightInset);
        return safeLeft + listWidthPx(usable, density) + dividerWidthPx(density);
    }

    /** Marks a sheet as the one that fills the screen and draws both panes itself. */
    public static void markMaster(View sheet) {
        markMaster(sheet, null);
    }

    /** Marks a master sheet and optionally registers its left list pane for inset-synced sizing. */
    public static void markMaster(View sheet, View listPane) {
        if (sheet == null) {
            return;
        }
        sheet.setTag(KEY_MASTER, Boolean.TRUE);
        sheet.setTag(KEY_LIST_PANE, listPane);
    }

    public static void setMasterDialog(Dialog dialog) {
        master = new WeakReference<>(dialog);
    }

    public static void clearMasterDialog(Dialog dialog) {
        if (master.get() == dialog) {
            master = new WeakReference<>(null);
        }
    }

    public static boolean hasShowingMaster() {
        Dialog list = master.get();
        return list != null && list.isShowing();
    }

    static boolean isMaster(View sheet) {
        return sheet != null && Boolean.TRUE.equals(sheet.getTag(KEY_MASTER));
    }

    static boolean shouldSplit(boolean splitActive, boolean isMaster, boolean hasShowingMaster) {
        return splitActive && (isMaster || hasShowingMaster);
    }

    /** Whether {@code sheet} should be laid out as a split pane rather than a normal bottom sheet. */
    public static boolean shouldSplit(View sheet) {
        if (sheet == null) {
            return false;
        }
        return shouldSplit(isActiveForView(sheet), isMaster(sheet), hasShowingMaster());
    }

    /** Ensures {@code backdrop} re-runs insets after rotation or window resize even when system insets stay equal. */
    static void attachInsetsReapplyOnResize(View backdrop) {
        if (backdrop == null || Boolean.TRUE.equals(backdrop.getTag(KEY_RESIZE_LISTENER))) {
            return;
        }
        backdrop.setTag(KEY_RESIZE_LISTENER, Boolean.TRUE);
        backdrop.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            boolean hadSize = (oldRight - oldLeft) > 0 && (oldBottom - oldTop) > 0;
            boolean sizeChanged = (right - left) != (oldRight - oldLeft) || (bottom - top) != (oldBottom - oldTop);
            if (hadSize && sizeChanged) {
                v.post(v::requestApplyInsets);
            }
        });
    }

    /** Requests insets immediately if attached, or as soon as {@code view} attaches to its window. */
    static void requestApplyInsetsWhenAttached(View view) {
        if (view == null) {
            return;
        }
        if (view.isAttachedToWindow()) {
            view.requestApplyInsets();
        } else {
            view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    v.removeOnAttachStateChangeListener(this);
                    v.requestApplyInsets();
                }

                @Override
                public void onViewDetachedFromWindow(View v) {}
            });
        }
    }

    /**
     * Lays a sheet out as a pane. Returns {@code false} when the normal sheet layout applies, after
     * undoing an earlier split.
     */
    static boolean apply(View backdrop, View sheet, int left, int top, int right, int bottom, int padLeft,
            int padTop, int padRight, int padBottom) {
        return apply(null, backdrop, sheet, left, top, right, bottom, padLeft, padTop, padRight, padBottom);
    }

    /**
     * Lays a sheet out as a pane and clears any child-dialog backdrop scrim or window dim so the
     * master list pane stays crisp. Returns {@code false} when the normal sheet layout applies,
     * after undoing an earlier split.
     */
    static boolean apply(Window window, View backdrop, View sheet, int left, int top, int right, int bottom,
            int padLeft, int padTop, int padRight, int padBottom) {
        if (backdrop == null || sheet == null || !(sheet.getLayoutParams() instanceof FrameLayout.LayoutParams)) {
            return false;
        }
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) sheet.getLayoutParams();
        boolean masterSheet = isMaster(sheet);
        if (!shouldSplit(isActiveForView(sheet), masterSheet, hasShowingMaster())) {
            restore(window, backdrop, sheet, params);
            return false;
        }
        Resources resources = sheet.getResources();
        DisplayMetrics dm = resources != null ? resources.getDisplayMetrics() : null;
        if (!masterSheet && (dm == null || dm.widthPixels <= 0)) {
            restore(window, backdrop, sheet, params);
            return false;
        }
        Object existingOriginal = sheet.getTag(KEY_ORIGINAL);
        Original original;
        boolean firstSplitPass = !(existingOriginal instanceof Original);
        if (firstSplitPass) {
            Drawable origBackdropBg = masterSheet ? null : backdrop.getBackground();
            original = new Original(params, squareCorners(sheet), !masterSheet, origBackdropBg);
            sheet.setTag(KEY_ORIGINAL, original);
        } else {
            original = (Original) existingOriginal;
        }
        int safeLeft = Math.max(0, left);
        int safeTop = Math.max(0, top);
        int safeRight = Math.max(0, right);
        int safeBottom = Math.max(0, bottom);
        int offset = 0;
        if (dm != null && dm.widthPixels > 0) {
            float density = dm.density > 0f ? dm.density : 1f;
            if (masterSheet) {
                Object listTag = sheet.getTag(KEY_LIST_PANE);
                if (listTag instanceof View) {
                    View listPane = (View) listTag;
                    ViewGroup.LayoutParams listParams = listPane.getLayoutParams();
                    int listWidth = listWidthPx(usableWidthPx(dm.widthPixels, safeLeft, safeRight), density);
                    if (listParams != null && listParams.width != listWidth) {
                        listParams.width = listWidth;
                        listPane.setLayoutParams(listParams);
                    }
                }
            } else {
                offset = rightPaneOffsetPx(dm.widthPixels, density, safeLeft, safeRight);
            }
        }
        params.width = ViewGroup.LayoutParams.MATCH_PARENT;
        params.height = ViewGroup.LayoutParams.MATCH_PARENT;
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.leftMargin = offset;
        params.rightMargin = 0;
        params.topMargin = 0;
        sheet.setLayoutParams(params);
        sheet.setPadding(padLeft + (masterSheet ? safeLeft : 0), padTop + safeTop, padRight + safeRight,
                Math.max(padBottom, safeBottom));
        if (masterSheet) {
            backdrop.setOnTouchListener(null);
            backdrop.setTag(KEY_TOUCH_LISTENER, null);
        } else {
            if (firstSplitPass || !isTransparentBackground(backdrop.getBackground())) {
                // Detach the saved background first so setBackgroundColor(TRANSPARENT) cannot
                // mutate an existing ColorDrawable in place before portrait restore.
                backdrop.setBackground(null);
                backdrop.setBackgroundColor(Color.TRANSPARENT);
            }
            if (window != null) {
                clearChildWindowScrim(window, original);
            }
            Object existing = backdrop.getTag(KEY_TOUCH_LISTENER);
            ListTouches listener;
            if (existing instanceof ListTouches && ((ListTouches) existing).isForSheet(sheet)) {
                listener = (ListTouches) existing;
                listener.setFallbackLeftLimitPx(offset);
            } else {
                listener = new ListTouches(sheet, offset);
                backdrop.setTag(KEY_TOUCH_LISTENER, listener);
                backdrop.setOnTouchListener(listener);
            }
        }
        return true;
    }

    private static void restore(Window window, View backdrop, View sheet, FrameLayout.LayoutParams params) {
        Object tag = sheet.getTag(KEY_ORIGINAL);
        if (!(tag instanceof Original)) {
            return;
        }
        Original original = (Original) tag;
        sheet.setTag(KEY_ORIGINAL, null);
        params.width = original.width;
        params.height = original.height;
        params.gravity = original.gravity;
        params.topMargin = original.topMargin;
        params.leftMargin = original.leftMargin;
        params.rightMargin = original.rightMargin;
        sheet.setLayoutParams(params);
        Drawable background = sheet.getBackground();
        if (original.corners != null && background instanceof GradientDrawable) {
            ((GradientDrawable) background.mutate()).setCornerRadii(original.corners);
        }
        if (backdrop != null) {
            if (original.childPane) {
                backdrop.setBackground(original.backdropBackground);
            }
            backdrop.setOnTouchListener(null);
            backdrop.setTag(KEY_TOUCH_LISTENER, null);
        }
        if (original.childPane && window != null) {
            if (original.clearedWindowBackground) {
                window.setBackgroundDrawable(original.windowBackground);
            }
            if (original.hasWindowDim) {
                if (original.hadDimBehind) {
                    safeAddDimBehindFlag(window);
                } else {
                    WindowManager.LayoutParams attrs = safeWindowAttributes(window);
                    if (attrs != null && (attrs.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0) {
                        safeClearDimBehindFlag(window);
                    }
                }
                safeSetDimAmount(window, original.dimAmount);
            }
        }
    }

    private static void clearChildWindowScrim(Window window, Original original) {
        View decor = window.getDecorView();
        Drawable currentDecorBg = decor != null ? decor.getBackground() : null;
        boolean alreadyTransparent = (original.appliedTransparentWindowBg != null
                && currentDecorBg == original.appliedTransparentWindowBg)
                || isTransparentBackground(currentDecorBg);
        if (!original.savedWindowState) {
            original.savedWindowState = true;
            if (!alreadyTransparent) {
                original.windowBackground = currentDecorBg;
                original.clearedWindowBackground = true;
            }
            WindowManager.LayoutParams attrs = safeWindowAttributes(window);
            if (attrs != null) {
                original.hasWindowDim = true;
                original.hadDimBehind = (attrs.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0;
                original.dimAmount = attrs.dimAmount;
            }
        }
        if (!alreadyTransparent) {
            if (!original.clearedWindowBackground) {
                original.windowBackground = currentDecorBg;
                original.clearedWindowBackground = true;
            }
            Drawable transparent = transparentDrawable();
            original.appliedTransparentWindowBg = transparent;
            window.setBackgroundDrawable(transparent);
        }
        WindowManager.LayoutParams attrs = safeWindowAttributes(window);
        if (attrs != null) {
            if ((attrs.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0) {
                safeClearDimBehindFlag(window);
            }
            if (attrs.dimAmount != 0f) {
                safeSetDimAmount(window, 0f);
            }
        } else {
            safeClearDimBehindFlag(window);
            safeSetDimAmount(window, 0f);
        }
    }

    private static WindowManager.LayoutParams safeWindowAttributes(Window window) {
        if (window == null) {
            return null;
        }
        WindowAttributesReader reader = windowAttributesReaderForTest;
        if (reader != null) {
            return reader.read(window);
        }
        try {
            return window.getAttributes();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static void safeClearDimBehindFlag(Window window) {
        try {
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        } catch (RuntimeException ignored) {
        }
    }

    private static void safeAddDimBehindFlag(Window window) {
        try {
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        } catch (RuntimeException ignored) {
        }
    }

    private static void safeSetDimAmount(Window window, float dimAmount) {
        try {
            window.setDimAmount(dimAmount);
        } catch (RuntimeException ignored) {
        }
    }

    private static Drawable transparentDrawable() {
        try {
            return new ColorDrawable(Color.TRANSPARENT);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static boolean isTransparentBackground(Drawable drawable) {
        if (drawable == null) {
            return true;
        }
        if (drawable instanceof ColorDrawable) {
            try {
                return ((ColorDrawable) drawable).getColor() == Color.TRANSPARENT;
            } catch (RuntimeException ignored) {
                return false;
            }
        }
        return false;
    }

    /** Panes meet edge to edge, so rounded corners would let the list show through. */
    private static float[] squareCorners(View sheet) {
        Drawable background = sheet.getBackground();
        if (!(background instanceof GradientDrawable)) {
            return null;
        }
        GradientDrawable shape = (GradientDrawable) background.mutate();
        float[] corners = null;
        try {
            float[] existing = shape.getCornerRadii();
            if (existing != null) {
                corners = existing.clone();
            }
        } catch (RuntimeException ignored) {
            // Shapes without per-corner radii throw on some versions; those keep square corners.
        }
        shape.setCornerRadii(new float[8]);
        return corners;
    }

    private static View masterDecorView() {
        Dialog list = master.get();
        if (list == null || !list.isShowing()) {
            return null;
        }
        Window window = list.getWindow();
        if (window == null) {
            return null;
        }
        return window.getDecorView();
    }

    private static int touchSlopPx(View view) {
        if (view == null) {
            return DEFAULT_TOUCH_SLOP_PX;
        }
        try {
            Context context = view.getContext();
            if (context == null) {
                return DEFAULT_TOUCH_SLOP_PX;
            }
            return ViewConfiguration.get(context).getScaledTouchSlop();
        } catch (RuntimeException ignored) {
            return DEFAULT_TOUCH_SLOP_PX;
        }
    }

    /**
     * Hands touches landing in the left pane to the list underneath, so one tap both closes the pane
     * and picks another entry (or focuses search), and the list can be scrolled while a pane is open.
     */
    static final class ListTouches implements View.OnTouchListener {
        private final View sheet;
        private int fallbackLeftLimitPx;
        private float downX;
        private float downY;
        private boolean moved;
        private boolean forwarding;

        ListTouches(View sheet, int fallbackLeftLimitPx) {
            this.sheet = sheet;
            this.fallbackLeftLimitPx = Math.max(0, fallbackLeftLimitPx);
        }

        boolean isForSheet(View candidate) {
            return sheet == candidate;
        }

        void setFallbackLeftLimitPx(int limitPx) {
            this.fallbackLeftLimitPx = Math.max(0, limitPx);
        }

        int leftPaneLimitPx() {
            int sheetLeft = 0;
            if (sheet != null) {
                try {
                    sheetLeft = sheet.getLeft();
                } catch (RuntimeException ignored) {
                    sheetLeft = 0;
                }
            }
            return sheetLeft > 0 ? sheetLeft : fallbackLeftLimitPx;
        }

        @Override
        public boolean onTouch(View backdrop, MotionEvent event) {
            if (backdrop == null || event == null) {
                return false;
            }
            return handleTouch(backdrop, event.getActionMasked(), event.getX(), event.getY(), event);
        }

        boolean handleTouch(View backdrop, int action, float x, float y, MotionEvent event) {
            if (backdrop == null) {
                return false;
            }
            if (action == MotionEvent.ACTION_DOWN) {
                forwarding = false;
                moved = false;
                if (x >= leftPaneLimitPx()) {
                    return false;
                }
                View decor = masterDecorView();
                if (decor == null) {
                    return false;
                }
                downX = x;
                downY = y;
                forwarding = true;
                decor.dispatchTouchEvent(event);
                return true;
            }
            if (!forwarding) {
                return false;
            }
            View decor = masterDecorView();
            if (decor == null) {
                forwarding = false;
                moved = false;
                return false;
            }
            switch (action) {
                case MotionEvent.ACTION_MOVE: {
                    if (!moved) {
                        int slop = touchSlopPx(backdrop);
                        moved = Math.hypot(x - downX, y - downY) > slop;
                    }
                    decor.dispatchTouchEvent(event);
                    return true;
                }
                case MotionEvent.ACTION_UP: {
                    forwarding = false;
                    if (!moved) {
                        int slop = touchSlopPx(backdrop);
                        moved = Math.hypot(x - downX, y - downY) > slop;
                    }
                    boolean tap = !moved;
                    moved = false;
                    decor.dispatchTouchEvent(event);
                    if (tap) {
                        backdrop.performClick();
                    }
                    return true;
                }
                case MotionEvent.ACTION_CANCEL: {
                    forwarding = false;
                    moved = false;
                    decor.dispatchTouchEvent(event);
                    return true;
                }
                default:
                    decor.dispatchTouchEvent(event);
                    return true;
            }
        }
    }
}
