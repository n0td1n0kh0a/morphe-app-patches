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
// Where everything on the camera screen goes when the phone is held sideways.

package me.toidicakhia.extension.locket.camera;

/**
 * Landscape camera layout in dp. The square viewfinder takes the full height in the middle, the
 * rail on its left holds the places to go and the rail on its right holds the capture controls, so
 * the right thumb shoots and the left thumb navigates. The sides stay the same in both landscape
 * directions; only the insets move.
 */
public final class LocketLandscapeLayout {

    public static final float MARGIN_DP = 12f;
    static final float ROUND_BUTTON_DP = 44f;
    static final float EDIT_BUTTON_DP = 48f;
    static final float SIDE_BUTTON_DP = 52f;
    static final float DOCK_HEIGHT_DP = 54f;
    static final float DOCK_MAX_WIDTH_DP = 204f;
    static final float HISTORY_HEIGHT_DP = 40f;
    /** Narrowest rail that still fits the dock's three targets. */
    static final float MIN_RAIL_DP = 156f;
    private static final float LIST_SHARE = 0.44f;
    private static final float SHEET_MAX_WIDTH_DP = 520f;
    /** Width of a month next to the height left for it. */
    private static final float MONTH_SHARE = 1.2f;
    private static final float ACCESSORIES_HEIGHT_DP = 54f;
    /** Locket's own side padding around the two buttons. */
    private static final float ACCESSORY_PADDING_DP = 20f;
    private static final float REPLY_HEIGHT_DP = 56f;
    private static final float REPLY_DOCK_ROOM_DP = 102f;
    private static final float BYLINE_HEIGHT_DP = 48f;
    private static final float PAGE_HEADER_DP = 44f;
    private static final float PAGE_DOCK_DP = 72f;
    private static final float MIN_SHUTTER_DP = 68f;
    private static final float MAX_SHUTTER_DP = 88f;

    public final float width;
    public final float height;
    /** {@code {left, top, right, bottom}} each. */
    public final float[] viewfinder;
    public final float[] leftRail;
    public final float[] rightRail;
    public final float[] profile;
    public final float[] rollcall;
    public final float[] friends;
    public final float[] history;
    public final float[] dock;
    /**
     * The Memories and Chats pages, right of the rail. Their stock header and dock room is moved
     * off the screen, because both controls are in the rail.
     */
    public final float[] page;
    /** The same for Memories, narrow enough to show a whole month at once. */
    public final float[] calendar;
    /** The profile menu, and beside it whatever is opened from it. */
    public final float[] list;
    public final float[] detail;
    /** Any other sheet, as wide as on an upright phone. */
    public final float[] sheet;
    /** Grid and share buttons of the History viewer, with the room Locket leaves under them. */
    public final float[] accessories;
    /** Sender and time beside a photo in History. */
    public final float[] byline;
    /** The reply bar below them, and the same with the room Locket leaves for an upright dock. */
    public final float[] reply;
    public final float[] replyBox;
    /** The row with that label, and who to send to in its place in review. */
    public final float[] historyLabel;
    /** Review-screen header ("Send to...") at the top of the left rail. */
    public final float[] sendHeader;
    public final float[] recipients;
    /** Review-screen save button at the top-right of the right rail. */
    public final float[] sendSave;
    /** Review-screen edit button in the right rail, clearing both save and captions. */
    public final float[] sendEdit;
    /** Flip in the camera, captions in review. */
    public final float[] upper;
    /** Shutter in the camera, send in review. */
    public final float[] main;
    /** Gallery in the camera, discard in review. */
    public final float[] lower;

    private LocketLandscapeLayout(float width, float height, float insetLeft, float insetTop, float insetRight,
            float insetBottom) {
        this.width = width;
        this.height = height;
        float safeWidth = width - insetLeft - insetRight;
        float safeHeight = height - insetTop - insetBottom;
        float side = Math.max(0f, Math.min(safeHeight - 2 * MARGIN_DP, safeWidth - 2 * MIN_RAIL_DP));
        float rail = (safeWidth - side) / 2f;
        float top = insetTop + (safeHeight - side) / 2f;
        float bottom = top + side;
        // When opposing horizontal insets narrow the square viewfinder on compact phones, the side
        // rails still span the full safe height so stacked controls never collide.
        float railHeight = Math.max(side, Math.max(0f, safeHeight - 2 * MARGIN_DP));
        float railTop = insetTop + (safeHeight - railHeight) / 2f;
        float railBottom = railTop + railHeight;
        viewfinder = new float[] {insetLeft + rail, top, insetLeft + rail + side, bottom};
        leftRail = new float[] {insetLeft, railTop, viewfinder[0], railBottom};
        rightRail = new float[] {viewfinder[2], railTop, width - insetRight, railBottom};

        float leftCenter = center(leftRail[0], leftRail[2]);
        float pair = ROUND_BUTTON_DP / 2f + 7f;
        rollcall = box(leftCenter - pair, railTop + ROUND_BUTTON_DP / 2f, ROUND_BUTTON_DP, ROUND_BUTTON_DP);
        profile = box(leftCenter + pair, railTop + ROUND_BUTTON_DP / 2f, ROUND_BUTTON_DP, ROUND_BUTTON_DP);
        float pill = Math.min(DOCK_MAX_WIDTH_DP, rail - 2 * MARGIN_DP);
        friends = box(leftCenter, rollcall[3] + 12f + ROUND_BUTTON_DP / 2f, Math.min(pill, 148f), ROUND_BUTTON_DP);
        dock = box(leftCenter, railBottom - DOCK_HEIGHT_DP / 2f, pill, DOCK_HEIGHT_DP);
        float dockGap = Math.max(0f, Math.min(12f, dock[1] - friends[3] - ACCESSORIES_HEIGHT_DP));
        history = box(leftCenter, dock[1] - dockGap - HISTORY_HEIGHT_DP / 2f, Math.min(pill, 148f), HISTORY_HEIGHT_DP);

        page = new float[] {dock[2] + MARGIN_DP, -PAGE_HEADER_DP, width - insetRight, height + PAGE_DOCK_DP};

        float sheetTop = insetTop + 8f;
        float split = insetLeft + safeWidth * LIST_SHARE;
        list = new float[] {insetLeft, sheetTop, split - 4f, height};
        detail = new float[] {split + 4f, sheetTop, width - insetRight, height};
        float sheetWidth = Math.min(safeWidth, SHEET_MAX_WIDTH_DP);
        float middleX = center(insetLeft, width - insetRight);
        sheet = new float[] {middleX - sheetWidth / 2f, sheetTop, middleX + sheetWidth / 2f, height};

        float month = Math.min(page[2] - page[0], safeHeight * MONTH_SHARE);
        float pageCenter = center(page[0], page[2]);
        calendar = new float[] {pageCenter - month / 2f, page[1], pageCenter + month / 2f, page[3]};
        float accessoriesTop = Math.max(friends[3], dock[1] - dockGap - ACCESSORIES_HEIGHT_DP);
        accessories = new float[] {leftCenter - pill / 2f - ACCESSORY_PADDING_DP, accessoriesTop,
                leftCenter + pill / 2f + ACCESSORY_PADDING_DP, dock[1] + insetBottom};
        historyLabel = new float[] {leftRail[0], history[1], leftRail[2], history[3]};
        sendHeader = box(leftCenter, railTop + ROUND_BUTTON_DP / 2f, Math.min(pill, 148f), ROUND_BUTTON_DP);
        recipients = new float[] {leftRail[0] + MARGIN_DP, sendHeader[3] + 8f, leftRail[2] - MARGIN_DP, railBottom};

        float rightCenter = center(rightRail[0], rightRail[2]);
        float middle = center(railTop, railBottom);
        byline = box(rightCenter, middle, rail - 2 * MARGIN_DP, BYLINE_HEIGHT_DP);
        reply = box(rightCenter, railBottom - REPLY_HEIGHT_DP / 2f, rail, REPLY_HEIGHT_DP);
        replyBox = new float[] {reply[0], reply[1], reply[2], reply[3] + REPLY_DOCK_ROOM_DP + insetBottom};
        float shutter = Math.max(MIN_SHUTTER_DP, Math.min(MAX_SHUTTER_DP, side * 0.23f));
        float reach = shutter / 2f + SIDE_BUTTON_DP / 2f + Math.min(32f, side * 0.08f);
        main = box(rightCenter, middle, shutter, shutter);
        upper = box(rightCenter, middle - reach, SIDE_BUTTON_DP, SIDE_BUTTON_DP);
        lower = box(rightCenter, middle + reach, SIDE_BUTTON_DP, SIDE_BUTTON_DP);
        float saveMargin = Math.min(MARGIN_DP, Math.max(0f, (rail - SIDE_BUTTON_DP) / 2f - ROUND_BUTTON_DP - 4f));
        sendSave = new float[] {rightRail[2] - saveMargin - ROUND_BUTTON_DP, railTop, rightRail[2] - saveMargin,
                railTop + ROUND_BUTTON_DP};
        float editRight = sendSave[0] - 4f;
        float editLeft = editRight - EDIT_BUTTON_DP;
        float editTop = Math.max(insetTop,
                Math.min(railBottom - EDIT_BUTTON_DP, center(sendSave[1], sendSave[3]) - EDIT_BUTTON_DP / 2f));
        float editBottom = editTop + EDIT_BUTTON_DP;
        if (editLeft < rightRail[0] || (editLeft < upper[2] + 4f && editBottom > upper[1])) {
            editLeft = rightRail[0] + 2f;
            editTop = Math.max(insetTop, railTop);
            editRight = editLeft + EDIT_BUTTON_DP;
            editBottom = editTop + EDIT_BUTTON_DP;
        }
        sendEdit = new float[] {editLeft, editTop, editRight, editBottom};
    }

    public static LocketLandscapeLayout of(float width, float height, float insetLeft, float insetTop, float insetRight,
            float insetBottom) {
        return new LocketLandscapeLayout(width, height, insetLeft, insetTop, insetRight, insetBottom);
    }

    /** Whether both rails fit beside a usable viewfinder; otherwise the screen should stay portrait. */
    public static boolean fits(float width, float height) {
        return width > height * 1.5f && width >= 560f && height >= 300f;
    }

    private static float center(float start, float end) {
        return (start + end) / 2f;
    }

    private static float[] box(float centerX, float centerY, float width, float height) {
        return new float[] {centerX - width / 2f, centerY - height / 2f, centerX + width / 2f, centerY + height / 2f};
    }
}
