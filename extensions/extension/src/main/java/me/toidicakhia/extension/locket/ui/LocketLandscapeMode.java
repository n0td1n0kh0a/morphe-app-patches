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
package me.toidicakhia.extension.locket.ui;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.view.View;
import android.view.Window;

import java.lang.ref.WeakReference;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

import me.toidicakhia.extension.locket.camera.LocketCompactPreviewScale;
import me.toidicakhia.extension.locket.camera.LocketLandscapeLayout;
import me.toidicakhia.extension.locket.debug.LocketLogger;

/**
 * Lets the system control rotation: for the whole app where its landscape layout fits, and for the
 * History viewer and the photo editor everywhere else.
 */
public final class LocketLandscapeMode {
    private static final String TAG = "LocketLandscapeMode";
    private static final float HISTORY_BOTTOM_RESERVE_DP = 158f;
    private static final float HISTORY_BYLINE_RESERVE_DP = 48f;

    private static WeakReference<Activity> host = new WeakReference<>(null);
    private static OrientationRequest orientation;
    private static volatile boolean historyVisible;
    private static boolean photoEditorVisible;

    private LocketLandscapeMode() {}

    /** Hooked by the optional patch before MainActivity creates its screen content. */
    public static void install(Activity activity) {
        if (!LocketUiKit.isActivityAlive(activity)) {
            return;
        }
        host = new WeakReference<>(activity);
        orientation = new OrientationRequest();
        historyVisible = false;
        photoEditorVisible = false;
        updateOrientation(activity);
        try {
            LocketLandscapeScreen.watch(activity);
        } catch (RuntimeException error) {
            LocketLogger.w(TAG, "Unable to watch landscape screen changes", error);
        }
    }

    public static boolean isInstalledOn(Activity activity) {
        return activity != null && host.get() == activity;
    }

    public static boolean isHistoryVisible() {
        return historyVisible;
    }

    static Activity host() {
        return host.get();
    }

    static void resetForTest() {
        host = new WeakReference<>(null);
        orientation = null;
        historyVisible = false;
        photoEditorVisible = false;
    }

    static boolean isHistoryRoute(Object route) {
        return route != null && "History".equals(route.toString());
    }

    public static void onHomeRoute(Object route) {
        Activity activity = host.get();
        if (!LocketUiKit.isActivityAlive(activity)) {
            return;
        }
        // Locket 2.6.2's History route (La7;) has this fixed, non-localized name.
        boolean visible = isHistoryRoute(route);
        if (historyVisible != visible) {
            historyVisible = visible;
            // Apply outside the stock composition and read the latest visibility when it runs.
            Window window = activity.getWindow();
            View decorView = window != null ? window.getDecorView() : null;
            if (decorView != null) {
                decorView.post(() -> updateOrientation(activity));
            } else {
                updateOrientation(activity);
            }
        }
    }

    public static void setPhotoEditorVisible(Activity activity, boolean visible) {
        if (!isInstalledOn(activity)) {
            return;
        }
        photoEditorVisible = visible;
        updateOrientation(activity);
    }

    static boolean shouldUnlockAppWide(float screenWidthDp, float screenHeightDp, boolean coverLayout) {
        if (coverLayout
                || !Float.isFinite(screenWidthDp) || !Float.isFinite(screenHeightDp)
                || screenWidthDp <= 0f || screenHeightDp <= 0f) {
            return false;
        }
        float longSide = Math.max(screenWidthDp, screenHeightDp);
        float shortSide = Math.min(screenWidthDp, screenHeightDp);
        return LocketLandscapeLayout.fits(longSide, shortSide);
    }

    static void updateOrientation(Activity activity) {
        if (!isInstalledOn(activity) || !LocketUiKit.isActivityAlive(activity) || orientation == null) {
            return;
        }
        try {
            updateOrientation(activity, LocketLandscapeScreen.windowSizeDp(activity));
        } catch (RuntimeException error) {
            LocketLogger.w(TAG, "Unable to update screen orientation", error);
        }
    }

    static void updateOrientation(Activity activity, float[] windowSizeDp) {
        if (!isInstalledOn(activity) || !LocketUiKit.isActivityAlive(activity) || orientation == null) {
            return;
        }
        try {
            float widthDp;
            float heightDp;
            if (windowSizeDp != null && windowSizeDp.length >= 2
                    && Float.isFinite(windowSizeDp[0]) && Float.isFinite(windowSizeDp[1])
                    && windowSizeDp[0] > 0f && windowSizeDp[1] > 0f) {
                widthDp = windowSizeDp[0];
                heightDp = windowSizeDp[1];
            } else {
                Resources resources = activity.getResources();
                Configuration configuration = resources != null ? resources.getConfiguration() : null;
                if (configuration == null) {
                    return;
                }
                widthDp = configuration.screenWidthDp;
                heightDp = configuration.screenHeightDp;
            }
            float longSide = Math.max(widthDp, heightDp);
            float shortSide = Math.min(widthDp, heightDp);
            boolean everywhere = shouldUnlockAppWide(longSide, shortSide,
                    LocketCompactPreviewScale.isCoverLayout());
            orientation.update(everywhere || historyVisible, photoEditorVisible,
                    activity::getRequestedOrientation, activity::setRequestedOrientation);
        } catch (RuntimeException error) {
            LocketLogger.w(TAG, "Unable to update screen orientation", error);
        }
    }

    public static float fitHistoryCard(float height, float side, float statusInset, float header, float navInset) {
        Activity activity = host.get();
        if (!LocketUiKit.isActivityAlive(activity) || LocketCompactPreviewScale.isCoverLayout()) {
            return side;
        }
        Resources resources = activity.getResources();
        Configuration configuration = resources != null ? resources.getConfiguration() : null;
        if (configuration == null || configuration.orientation != Configuration.ORIENTATION_LANDSCAPE) {
            return side;
        }
        LocketLandscapeLayout places;
        try {
            LocketComposeBridge.observeWindow();
            places = LocketLandscapeScreen.places(activity);
        } catch (RuntimeException error) {
            LocketLogger.w(TAG, "Unable to measure landscape history card", error);
            places = null;
        }
        if (places != null && places.viewfinder != null && places.viewfinder.length >= 3) {
            float viewfinderWidth = places.viewfinder[2] - places.viewfinder[0];
            if (Float.isFinite(viewfinderWidth) && viewfinderWidth > 0f) {
                return viewfinderWidth;
            }
        }
        return fitHistorySquare(height, side, statusInset, header, navInset);
    }

    static float fitHistorySquare(float height, float side, float statusInset, float header, float navInset) {
        if (!Float.isFinite(height) || height <= 0f
                || !Float.isFinite(side)
                || !Float.isFinite(statusInset)
                || !Float.isFinite(header)
                || !Float.isFinite(navInset)) {
            return side;
        }
        float available = height - statusInset - header - navInset
                - HISTORY_BOTTOM_RESERVE_DP - HISTORY_BYLINE_RESERVE_DP;
        return Math.min(side, Math.max(1f, available));
    }

    static final class OrientationRequest {
        private Integer previous;

        void update(boolean history, boolean editor, IntSupplier current, IntConsumer request) {
            if (history || editor) {
                if (previous == null) {
                    int saved = current.getAsInt();
                    if (saved != ActivityInfo.SCREEN_ORIENTATION_USER) {
                        request.accept(ActivityInfo.SCREEN_ORIENTATION_USER);
                    }
                    previous = saved;
                }
            } else if (previous != null) {
                if (current.getAsInt() == ActivityInfo.SCREEN_ORIENTATION_USER
                        && previous != ActivityInfo.SCREEN_ORIENTATION_USER) {
                    request.accept(previous);
                }
                previous = null;
            }
        }
    }
}
