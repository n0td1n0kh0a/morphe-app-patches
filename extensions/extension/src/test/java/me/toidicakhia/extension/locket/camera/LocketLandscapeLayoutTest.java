package me.toidicakhia.extension.locket.camera;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class LocketLandscapeLayoutTest {

    private static final float EPS = 0.01f;

    /** width, height, then left, top, right and bottom insets, in dp. */
    private static final float[][] PHONES = {
        // Compact phones (568x320, 640x360)
        {568, 320, 0, 0, 0, 0},
        {568, 320, 32, 0, 0, 0},
        {568, 320, 0, 0, 32, 0},
        {568, 320, 40, 0, 0, 0},
        {568, 320, 0, 0, 40, 0},
        {568, 320, 40, 24, 0, 16},
        {568, 320, 0, 24, 40, 16},
        {568, 320, 40, 24, 48, 0},
        {568, 320, 48, 24, 40, 0},
        {568, 320, 0, 24, 0, 16},
        {640, 360, 0, 0, 0, 0},
        {640, 360, 48, 0, 0, 0},
        {640, 360, 0, 0, 48, 0},
        {640, 360, 32, 24, 0, 16},
        {640, 360, 0, 24, 32, 16},
        // Standard phones (800x360, 873x393, 914x411)
        {800, 360, 0, 0, 0, 0},
        {800, 360, 0, 24, 0, 16},
        {800, 360, 36, 24, 0, 16},
        {800, 360, 0, 24, 36, 16},
        {873, 393, 36, 0, 48, 0},
        {873, 393, 48, 0, 36, 0},
        {873, 393, 36, 24, 48, 16},
        {914, 411, 0, 0, 0, 0},
        {914, 411, 40, 0, 0, 0},
        {914, 411, 0, 0, 40, 0},
        {914, 411, 40, 28, 0, 20},
        {914, 411, 0, 28, 40, 20},
        // Extra-wide phones (1000x400)
        {1000, 400, 0, 0, 0, 0},
        {1000, 400, 44, 0, 0, 16},
        {1000, 400, 0, 0, 44, 16},
        {1000, 400, 44, 24, 48, 16},
    };

    @Test
    void nothingOverlapsOrLeavesTheSafeAreaOnAnyPhone() {
        for (float[] p : PHONES) {
            LocketLandscapeLayout l = layoutOf(p);
            String at = describe(p);
            assertTrue(LocketLandscapeLayout.fits(p[0], p[1]), at);
            assertEquals(p[0], l.width, EPS, at + " width");
            assertEquals(p[1], l.height, EPS, at + " height");
            assertEquals(rectWidth(l.viewfinder), rectHeight(l.viewfinder), EPS, at + " square");
            assertApart(p, at + " camera", l.viewfinder, l.profile, l.rollcall, l.friends, l.history, l.dock, l.upper,
                    l.main, l.lower);
            assertApart(p, at + " History", l.viewfinder, l.profile, l.rollcall, l.friends, l.dock, l.byline, l.reply);
            assertApart(p, at + " History label", l.viewfinder, l.profile, l.rollcall, l.friends, l.historyLabel,
                    l.dock);
            assertApart(p, at + " Review", l.viewfinder, l.sendHeader, l.recipients, l.sendSave, l.sendEdit, l.upper,
                    l.main, l.lower);
        }
    }

    @Test
    void railsAndViewfinderPartitionTheSafeAreaSymmetrically() {
        for (float[] p : PHONES) {
            LocketLandscapeLayout l = layoutOf(p);
            String at = describe(p);
            float safeLeft = p[2];
            float safeTop = p[3];
            float safeRight = p[0] - p[4];
            float safeBottom = p[1] - p[5];

            assertValidRect(l.viewfinder, at + " viewfinder");
            assertValidRect(l.leftRail, at + " leftRail");
            assertValidRect(l.rightRail, at + " rightRail");

            assertEquals(safeLeft, l.leftRail[0], EPS, at + " leftRail left");
            assertEquals(l.viewfinder[0], l.leftRail[2], EPS, at + " leftRail touches viewfinder");
            assertEquals(l.viewfinder[2], l.rightRail[0], EPS, at + " rightRail touches viewfinder");
            assertEquals(safeRight, l.rightRail[2], EPS, at + " rightRail right");

            assertEquals(l.leftRail[1], l.rightRail[1], EPS, at + " equal rail tops");
            assertEquals(l.leftRail[3], l.rightRail[3], EPS, at + " equal rail bottoms");
            assertTrue(l.leftRail[1] <= l.viewfinder[1] + EPS, at + " rail top covers viewfinder top");
            assertTrue(l.leftRail[3] >= l.viewfinder[3] - EPS, at + " rail bottom covers viewfinder bottom");
            assertEquals(l.leftRail[1] - safeTop, safeBottom - l.leftRail[3], EPS, at + " rail vertical centering");

            assertTrue(l.viewfinder[1] >= safeTop + LocketLandscapeLayout.MARGIN_DP - EPS, at + " top margin");
            assertTrue(l.viewfinder[3] <= safeBottom - LocketLandscapeLayout.MARGIN_DP + EPS, at + " bottom margin");
            assertEquals(l.viewfinder[1] - safeTop, safeBottom - l.viewfinder[3], EPS, at + " vertical centering");

            assertEquals(rectWidth(l.leftRail), rectWidth(l.rightRail), EPS, at + " equal rail widths");
            assertTrue(rectWidth(l.leftRail) >= LocketLandscapeLayout.MIN_RAIL_DP - EPS, at + " min rail width");
            assertArrayEquals(
                    new float[] {
                        l.leftRail[0] + LocketLandscapeLayout.MARGIN_DP,
                        l.sendHeader[3] + 8f,
                        l.leftRail[2] - LocketLandscapeLayout.MARGIN_DP,
                        l.leftRail[3],
                    },
                    l.recipients,
                    EPS,
                    at + " recipients cleanly below sendHeader");
        }
    }

    @Test
    void leftRailControlsObeyGeometryInvariants() {
        for (float[] p : PHONES) {
            LocketLandscapeLayout l = layoutOf(p);
            String at = describe(p);
            float leftCenter = centerX(l.leftRail);

            assertInside(l.leftRail, l.rollcall, at + " rollcall in leftRail");
            assertInside(l.leftRail, l.profile, at + " profile in leftRail");
            assertInside(l.leftRail, l.friends, at + " friends in leftRail");
            assertInside(l.leftRail, l.history, at + " history in leftRail");
            assertInside(l.leftRail, l.historyLabel, at + " historyLabel in leftRail");
            assertInside(l.leftRail, l.dock, at + " dock in leftRail");
            assertInside(l.leftRail, l.sendHeader, at + " sendHeader in leftRail");
            assertInside(l.leftRail, l.recipients, at + " recipients in leftRail");

            assertEquals(LocketLandscapeLayout.ROUND_BUTTON_DP, rectWidth(l.rollcall), EPS, at + " rollcall width");
            assertEquals(LocketLandscapeLayout.ROUND_BUTTON_DP, rectHeight(l.rollcall), EPS, at + " rollcall height");
            assertEquals(LocketLandscapeLayout.ROUND_BUTTON_DP, rectWidth(l.profile), EPS, at + " profile width");
            assertEquals(LocketLandscapeLayout.ROUND_BUTTON_DP, rectHeight(l.profile), EPS, at + " profile height");
            assertEquals(l.leftRail[1], l.rollcall[1], EPS, at + " rollcall top");
            assertEquals(l.leftRail[1], l.profile[1], EPS, at + " profile top");
            assertTrue(l.rollcall[2] < l.profile[0], at + " rollcall left of profile");
            assertEquals(leftCenter - centerX(l.rollcall), centerX(l.profile) - leftCenter, EPS,
                    at + " top pair symmetry");

            assertEquals(leftCenter, centerX(l.sendHeader), EPS, at + " sendHeader centered");
            assertEquals(l.leftRail[1], l.sendHeader[1], EPS, at + " sendHeader top");
            assertEquals(rectWidth(l.friends), rectWidth(l.sendHeader), EPS, at + " sendHeader matches friends width");
            assertEquals(rectHeight(l.friends), rectHeight(l.sendHeader), EPS,
                    at + " sendHeader matches friends height");
            assertTrue(l.recipients[1] >= l.sendHeader[3] + 8f - EPS, at + " recipients below sendHeader");

            assertEquals(leftCenter, centerX(l.friends), EPS, at + " friends centered");
            assertEquals(LocketLandscapeLayout.ROUND_BUTTON_DP, rectHeight(l.friends), EPS, at + " friends height");
            assertEquals(l.rollcall[3] + 12f, l.friends[1], EPS, at + " friends below top pair");
            assertTrue(rectWidth(l.friends) <= 148f + EPS, at + " friends width cap");

            assertEquals(leftCenter, centerX(l.dock), EPS, at + " dock centered");
            assertEquals(LocketLandscapeLayout.DOCK_HEIGHT_DP, rectHeight(l.dock), EPS, at + " dock height");
            assertEquals(l.leftRail[3], l.dock[3], EPS, at + " dock flush with leftRail bottom");
            assertTrue(rectWidth(l.dock) <= LocketLandscapeLayout.DOCK_MAX_WIDTH_DP + EPS, at + " dock max width");
            assertTrue(rectWidth(l.dock) <= rectWidth(l.leftRail) - 2 * LocketLandscapeLayout.MARGIN_DP + EPS,
                    at + " dock fits rail margin");

            float expectedDockGap = Math.max(0f, Math.min(12f, l.dock[1] - l.friends[3] - 54f));
            assertEquals(leftCenter, centerX(l.history), EPS, at + " history centered");
            assertEquals(LocketLandscapeLayout.HISTORY_HEIGHT_DP, rectHeight(l.history), EPS, at + " history height");
            assertEquals(l.dock[1] - expectedDockGap, l.history[3], EPS, at + " history above dock");
            assertTrue(l.friends[3] <= l.history[1] + EPS, at + " history below friends");
            assertTrue(rectWidth(l.history) <= 148f + EPS, at + " history width cap");
            assertEquals(rectWidth(l.friends), rectWidth(l.history), EPS, at + " friends and history match width");

            assertEquals(l.leftRail[0], l.historyLabel[0], EPS, at + " historyLabel left");
            assertEquals(l.leftRail[2], l.historyLabel[2], EPS, at + " historyLabel right");
            assertEquals(l.history[1], l.historyLabel[1], EPS, at + " historyLabel top");
            assertEquals(l.history[3], l.historyLabel[3], EPS, at + " historyLabel bottom");

            assertValidRect(l.accessories, at + " accessories");
            assertEquals(leftCenter, centerX(l.accessories), EPS, at + " accessories centered");
            assertEquals(rectWidth(l.dock) + 40f, rectWidth(l.accessories), EPS,
                    at + " accessories includes Locket side padding");
            assertEquals(Math.max(l.friends[3], l.dock[1] - expectedDockGap - 54f), l.accessories[1], EPS,
                    at + " accessories top");
            assertEquals(l.dock[1], l.accessories[3] - p[5], EPS, at + " accessories bottom clears dock");
            assertTrue(l.friends[3] <= l.accessories[1] + EPS, at + " accessories below friends");
        }
    }

    @Test
    void rightRailControlsObeyGeometryInvariants() {
        for (float[] p : PHONES) {
            LocketLandscapeLayout l = layoutOf(p);
            String at = describe(p);
            float rightCenter = centerX(l.rightRail);
            float railMiddle = centerY(l.rightRail);

            assertInside(l.rightRail, l.upper, at + " upper in rightRail");
            assertInside(l.rightRail, l.main, at + " main in rightRail");
            assertInside(l.rightRail, l.lower, at + " lower in rightRail");
            assertInside(l.rightRail, l.sendSave, at + " sendSave in rightRail");
            assertInside(l.rightRail, l.byline, at + " byline in rightRail");
            assertInside(l.rightRail, l.reply, at + " reply in rightRail");

            assertEquals(LocketLandscapeLayout.ROUND_BUTTON_DP, rectWidth(l.sendSave), EPS, at + " sendSave width");
            assertEquals(LocketLandscapeLayout.ROUND_BUTTON_DP, rectHeight(l.sendSave), EPS, at + " sendSave height");
            assertEquals(l.rightRail[1], l.sendSave[1], EPS, at + " sendSave top");
            assertTrue(l.sendSave[0] >= l.upper[2] - EPS, at + " sendSave clears upper horizontally");
            assertTrue(l.sendSave[3] <= l.main[1] + EPS, at + " sendSave above main");

            assertValidRect(l.sendEdit, at + " sendEdit valid");
            assertEquals(LocketLandscapeLayout.EDIT_BUTTON_DP, rectWidth(l.sendEdit), EPS, at + " sendEdit width");
            assertEquals(LocketLandscapeLayout.EDIT_BUTTON_DP, rectHeight(l.sendEdit), EPS, at + " sendEdit height");
            assertTrue(l.sendEdit[0] >= l.rightRail[0] - EPS && l.sendEdit[2] <= l.rightRail[2] + EPS,
                    at + " sendEdit horizontally inside rightRail");
            assertTrue(l.sendEdit[1] >= p[3] - EPS && l.sendEdit[3] <= l.rightRail[3] + EPS,
                    at + " sendEdit vertically inside safe area");
            assertTrue(l.sendEdit[3] <= l.main[1] + EPS, at + " sendEdit above main");
            assertTrue(l.sendEdit[2] <= l.sendSave[0] + EPS, at + " sendEdit left of sendSave");
            boolean editClearsUpper = l.sendEdit[2] <= l.upper[0] + EPS
                    || l.sendEdit[0] >= l.upper[2] - EPS
                    || l.sendEdit[3] <= l.upper[1] + EPS
                    || l.sendEdit[1] >= l.upper[3] - EPS;
            assertTrue(editClearsUpper, at + " sendEdit clears upper");

            assertEquals(rightCenter, centerX(l.upper), EPS, at + " upper centered");
            assertEquals(rightCenter, centerX(l.main), EPS, at + " main centered");
            assertEquals(rightCenter, centerX(l.lower), EPS, at + " lower centered");
            assertEquals(railMiddle, centerY(l.main), EPS, at + " main vertically centered");

            float shutter = rectWidth(l.main);
            assertEquals(shutter, rectHeight(l.main), EPS, at + " main square");
            assertTrue(shutter >= 68f - EPS && shutter <= 88f + EPS, at + " shutter bounds");
            assertEquals(LocketLandscapeLayout.SIDE_BUTTON_DP, rectWidth(l.upper), EPS, at + " upper width");
            assertEquals(LocketLandscapeLayout.SIDE_BUTTON_DP, rectHeight(l.upper), EPS, at + " upper height");
            assertEquals(LocketLandscapeLayout.SIDE_BUTTON_DP, rectWidth(l.lower), EPS, at + " lower width");
            assertEquals(LocketLandscapeLayout.SIDE_BUTTON_DP, rectHeight(l.lower), EPS, at + " lower height");
            float upperGap = l.main[1] - l.upper[3];
            float lowerGap = l.lower[1] - l.main[3];
            assertTrue(upperGap > 0f, at + " upper gap positive");
            assertEquals(upperGap, lowerGap, EPS, at + " upper and lower symmetric around main");

            assertEquals(rightCenter, centerX(l.byline), EPS, at + " byline centered");
            assertEquals(railMiddle, centerY(l.byline), EPS, at + " byline vertically centered");
            assertEquals(rectWidth(l.rightRail) - 2 * LocketLandscapeLayout.MARGIN_DP, rectWidth(l.byline), EPS,
                    at + " byline width");
            assertEquals(48f, rectHeight(l.byline), EPS, at + " byline height");

            assertEquals(l.rightRail[0], l.reply[0], EPS, at + " reply left");
            assertEquals(l.rightRail[2], l.reply[2], EPS, at + " reply right");
            assertEquals(56f, rectHeight(l.reply), EPS, at + " reply height");
            assertEquals(l.rightRail[3], l.reply[3], EPS, at + " reply flush with rightRail bottom");
            assertTrue(l.byline[3] <= l.reply[1] + EPS, at + " byline above reply");

            assertValidRect(l.replyBox, at + " replyBox");
            assertEquals(l.reply[0], l.replyBox[0], EPS, at + " replyBox left");
            assertEquals(l.reply[1], l.replyBox[1], EPS, at + " replyBox top");
            assertEquals(l.reply[2], l.replyBox[2], EPS, at + " replyBox right");
            assertEquals(102f + p[5], l.replyBox[3] - l.reply[3], EPS, at + " replyBox dock room");
        }
    }

    @Test
    void pagesAndSheetsStayBesideEachOther() {
        for (float[] p : PHONES) {
            LocketLandscapeLayout l = layoutOf(p);
            String at = describe(p);
            float safeLeft = p[2];
            float safeTop = p[3];
            float safeRight = p[0] - p[4];
            float safeWidth = safeRight - safeLeft;
            float safeHeight = p[1] - p[3] - p[5];

            assertValidRect(l.page, at + " page");
            assertEquals(l.dock[2] + LocketLandscapeLayout.MARGIN_DP, l.page[0], EPS, at + " page clears dock");
            assertEquals(safeRight, l.page[2], EPS, at + " page right");
            assertTrue(l.page[1] < 0f, at + " page header shifted off-screen");
            assertTrue(l.page[3] > p[1], at + " page dock room shifted off-screen");

            assertValidRect(l.calendar, at + " calendar");
            assertTrue(l.page[0] <= l.calendar[0] + EPS && l.calendar[2] <= l.page[2] + EPS,
                    at + " month inside the page");
            assertEquals(l.calendar[0] - l.page[0], l.page[2] - l.calendar[2], EPS, at + " calendar centered in page");
            assertEquals(l.page[1], l.calendar[1], EPS, at + " calendar top");
            assertEquals(l.page[3], l.calendar[3], EPS, at + " calendar bottom");
            assertTrue(rectWidth(l.calendar) <= safeHeight * 1.2f + EPS, at + " calendar width bounded by height");

            assertValidRect(l.list, at + " list");
            assertValidRect(l.detail, at + " detail");
            assertEquals(safeLeft, l.list[0], EPS, at + " list left");
            assertEquals(safeRight, l.detail[2], EPS, at + " detail right");
            assertEquals(8f, l.detail[0] - l.list[2], EPS, at + " two-pane gutter");
            assertEquals(safeTop + 8f, l.list[1], EPS, at + " list top");
            assertEquals(safeTop + 8f, l.detail[1], EPS, at + " detail top");
            assertEquals(p[1], l.list[3], EPS, at + " list bottom");
            assertEquals(p[1], l.detail[3], EPS, at + " detail bottom");
            assertTrue(rectWidth(l.list) < rectWidth(l.detail), at + " detail wider than list");

            assertValidRect(l.sheet, at + " sheet");
            assertTrue(l.sheet[0] >= safeLeft - EPS && l.sheet[2] <= safeRight + EPS, at + " sheet inside safe width");
            assertEquals(l.sheet[0] - safeLeft, safeRight - l.sheet[2], EPS, at + " sheet centered");
            assertEquals(Math.min(safeWidth, 520f), rectWidth(l.sheet), EPS, at + " sheet width");
            assertEquals(safeTop + 8f, l.sheet[1], EPS, at + " sheet top");
            assertEquals(p[1], l.sheet[3], EPS, at + " sheet bottom");

            assertTrue(l.accessories[3] - p[5] <= l.dock[1] + EPS, at + " History buttons above the dock");
        }
    }

    @Test
    void asymmetricCutoutsKeepSidesFixedAndShiftRigidlyBetweenRotations() {
        float[][] cases = {
            {568, 320, 32, 0, 0},
            {568, 320, 40, 0, 0},
            {640, 360, 40, 24, 16},
            {800, 360, 36, 24, 16},
            {873, 393, 40, 0, 20},
            {914, 411, 40, 28, 20},
            {1000, 400, 44, 24, 16},
        };
        for (float[] c : cases) {
            float w = c[0];
            float h = c[1];
            float cutout = c[2];
            float top = c[3];
            float bottom = c[4];
            LocketLandscapeLayout rot1 = LocketLandscapeLayout.of(w, h, cutout, top, 0f, bottom);
            LocketLandscapeLayout rot3 = LocketLandscapeLayout.of(w, h, 0f, top, cutout, bottom);
            String at = w + "x" + h + " cutout=" + cutout;

            // Left cutout clears left edge on ROT=1; right cutout clears right edge on ROT=3.
            assertEquals(cutout, rot1.leftRail[0], EPS, at + " ROT=1 clears left cutout");
            assertEquals(w, rot1.rightRail[2], EPS, at + " ROT=1 reaches right edge");
            assertEquals(0f, rot3.leftRail[0], EPS, at + " ROT=3 reaches left edge");
            assertEquals(w - cutout, rot3.rightRail[2], EPS, at + " ROT=3 clears right cutout");

            // Left and right sides stay fixed in both landscape directions; every rect shifts by -cutout.
            assertAllRectsShifted(rot1, rot3, -cutout, at);
        }

        // Asymmetric left cutout + right 3-button nav bar vs swapped sides.
        LocketLandscapeLayout navRight = LocketLandscapeLayout.of(873, 393, 36, 24, 48, 16);
        LocketLandscapeLayout navLeft = LocketLandscapeLayout.of(873, 393, 48, 24, 36, 16);
        assertAllRectsShifted(navRight, navLeft, 12f, "873x393 swapped cutout/nav");
    }

    @Test
    void extraWideAndCompactPhonesHitExpectedCapsAndClamps() {
        LocketLandscapeLayout wide = LocketLandscapeLayout.of(1000, 400, 0, 0, 0, 0);
        assertEquals(204f, rectWidth(wide.dock), EPS, "wide dock cap fits stock 203dp dock at 1.0x");
        assertEquals(54f, rectHeight(wide.dock), EPS, "dock height matches stock 54dp dock");
        assertEquals(520f, rectWidth(wide.sheet), EPS, "wide sheet cap");
        assertEquals(400f * 1.2f, rectWidth(wide.calendar), EPS, "wide calendar capped by height");
        assertTrue(rectWidth(wide.calendar) < rectWidth(wide.page), "wide calendar narrower than page");

        LocketLandscapeLayout compact = LocketLandscapeLayout.of(568, 320, 0, 0, 0, 0);
        assertEquals(68f, rectWidth(compact.main), EPS, "compact shutter lower clamp");
        assertEquals(LocketLandscapeLayout.MIN_RAIL_DP, rectWidth(compact.leftRail), EPS, "compact min rail");
        assertEquals(256f, rectWidth(compact.viewfinder), EPS, "compact width-bound viewfinder");

        LocketLandscapeLayout tightCutout = LocketLandscapeLayout.of(568, 320, 40, 0, 0, 0);
        assertTrue(tightCutout.accessories[1] >= tightCutout.friends[3] - EPS,
                "568x320 + 40dp cutout accessories below friends");
        assertTrue(tightCutout.accessories[3] <= tightCutout.dock[1] + EPS,
                "568x320 + 40dp cutout accessories above dock");
        assertTrue(tightCutout.history[1] >= tightCutout.friends[3] - EPS,
                "568x320 + 40dp cutout history below friends");
        assertTrue(tightCutout.history[3] <= tightCutout.dock[1] + EPS,
                "568x320 + 40dp cutout history above dock");

        LocketLandscapeLayout tall = LocketLandscapeLayout.of(914, 411, 40, 0, 0, 0);
        assertEquals(411 - 2 * LocketLandscapeLayout.MARGIN_DP, rectHeight(tall.viewfinder), EPS);
        assertEquals(88f, rectWidth(tall.main), EPS, "tall phone shutter upper clamp");
        assertEquals(204f, rectWidth(tall.dock), EPS, "tall phone dock fits stock 203dp dock at 1.0x");
    }

    @Test
    void viewfinderUsesTheWholeHeightOnATallPhone() {
        LocketLandscapeLayout l = LocketLandscapeLayout.of(914, 411, 40, 0, 0, 0);
        assertEquals(411 - 2 * LocketLandscapeLayout.MARGIN_DP, l.viewfinder[3] - l.viewfinder[1], EPS);
    }

    @Test
    void portraitAndTinyWindowsKeepTheStockLayout() {
        // Portrait phones
        assertFalse(LocketLandscapeLayout.fits(411, 914));
        assertFalse(LocketLandscapeLayout.fits(360, 800));
        assertFalse(LocketLandscapeLayout.fits(320, 568));

        // Aspect ratio boundary: requires width > height * 1.5f
        assertFalse(LocketLandscapeLayout.fits(600, 400));
        assertFalse(LocketLandscapeLayout.fits(900, 600));
        assertTrue(LocketLandscapeLayout.fits(600.1f, 400));
        assertTrue(LocketLandscapeLayout.fits(560, 373));
        assertFalse(LocketLandscapeLayout.fits(560, 374));

        // Width boundary: requires width >= 560f
        assertFalse(LocketLandscapeLayout.fits(559.9f, 300));
        assertTrue(LocketLandscapeLayout.fits(560f, 300));

        // Height boundary: requires height >= 300f
        assertFalse(LocketLandscapeLayout.fits(560f, 299.9f));
        assertFalse(LocketLandscapeLayout.fits(800f, 299.9f));
        assertTrue(LocketLandscapeLayout.fits(800f, 300f));

        // Tablets and unfolded squarish screens
        assertFalse(LocketLandscapeLayout.fits(1024, 768));
        assertFalse(LocketLandscapeLayout.fits(1194, 834));
        assertFalse(LocketLandscapeLayout.fits(844, 674));
        assertFalse(LocketLandscapeLayout.fits(600, 560));

        // Cover screens and tiny windows
        assertFalse(LocketLandscapeLayout.fits(380, 360));
        assertFalse(LocketLandscapeLayout.fits(412, 360));
        assertFalse(LocketLandscapeLayout.fits(500, 280));

        // Degenerate dimensions
        assertFalse(LocketLandscapeLayout.fits(0, 0));
        assertFalse(LocketLandscapeLayout.fits(560, 0));
        assertFalse(LocketLandscapeLayout.fits(-800, 360));
        assertFalse(LocketLandscapeLayout.fits(800, -360));
        assertFalse(LocketLandscapeLayout.fits(Float.NaN, 360));
        assertFalse(LocketLandscapeLayout.fits(800, Float.NaN));

        // Valid landscape phones across tiers
        assertTrue(LocketLandscapeLayout.fits(568, 320));
        assertTrue(LocketLandscapeLayout.fits(640, 360));
        assertTrue(LocketLandscapeLayout.fits(800, 360));
        assertTrue(LocketLandscapeLayout.fits(873, 393));
        assertTrue(LocketLandscapeLayout.fits(914, 411));
        assertTrue(LocketLandscapeLayout.fits(1000, 400));
    }

    private static LocketLandscapeLayout layoutOf(float[] p) {
        return LocketLandscapeLayout.of(p[0], p[1], p[2], p[3], p[4], p[5]);
    }

    private static String describe(float[] p) {
        return (int) p[0] + "x" + (int) p[1] + " insets(" + (int) p[2] + "," + (int) p[3] + "," + (int) p[4] + ","
                + (int) p[5] + ")";
    }

    private static float rectWidth(float[] r) {
        return r[2] - r[0];
    }

    private static float rectHeight(float[] r) {
        return r[3] - r[1];
    }

    private static float centerX(float[] r) {
        return (r[0] + r[2]) / 2f;
    }

    private static float centerY(float[] r) {
        return (r[1] + r[3]) / 2f;
    }

    private static void assertValidRect(float[] r, String label) {
        assertEquals(4, r.length, label + " length");
        assertTrue(Float.isFinite(r[0]) && Float.isFinite(r[1]) && Float.isFinite(r[2]) && Float.isFinite(r[3]),
                label + " finite");
        assertTrue(r[2] > r[0] && r[3] > r[1], label + " positive size");
    }

    private static void assertInside(float[] container, float[] inner, String label) {
        assertValidRect(inner, label);
        assertTrue(inner[0] >= container[0] - EPS && inner[1] >= container[1] - EPS
                && inner[2] <= container[2] + EPS && inner[3] <= container[3] + EPS, label);
    }

    private static void assertApart(float[] p, String at, float[]... all) {
        float[] safe = {p[2], p[3], p[0] - p[4], p[1] - p[5]};
        for (int i = 0; i < all.length; i++) {
            assertInside(safe, all[i], at + " inside, item " + i);
            for (int j = i + 1; j < all.length; j++) {
                boolean apart = all[i][2] <= all[j][0] + EPS || all[j][2] <= all[i][0] + EPS
                        || all[i][3] <= all[j][1] + EPS || all[j][3] <= all[i][1] + EPS;
                assertTrue(apart, at + " items " + i + " and " + j + " overlap");
            }
        }
    }

    private static void assertAllRectsShifted(LocketLandscapeLayout a, LocketLandscapeLayout b, float dx, String at) {
        String[] names = {
            "viewfinder", "leftRail", "rightRail", "profile", "rollcall", "friends", "history", "historyLabel",
            "dock", "page", "calendar", "list", "detail", "sheet", "accessories", "byline", "reply", "replyBox",
            "sendHeader", "recipients", "sendSave", "sendEdit", "upper", "main", "lower",
        };
        float[][] ra = allRects(a);
        float[][] rb = allRects(b);
        for (int i = 0; i < names.length; i++) {
            String label = at + " " + names[i];
            assertEquals(ra[i][0] + dx, rb[i][0], EPS, label + " left");
            assertEquals(ra[i][1], rb[i][1], EPS, label + " top");
            assertEquals(ra[i][2] + dx, rb[i][2], EPS, label + " right");
            assertEquals(ra[i][3], rb[i][3], EPS, label + " bottom");
        }
    }

    private static float[][] allRects(LocketLandscapeLayout l) {
        return new float[][] {
            l.viewfinder, l.leftRail, l.rightRail, l.profile, l.rollcall, l.friends, l.history, l.historyLabel,
            l.dock, l.page, l.calendar, l.list, l.detail, l.sheet, l.accessories, l.byline, l.reply, l.replyBox,
            l.sendHeader, l.recipients, l.sendSave, l.sendEdit, l.upper, l.main, l.lower,
        };
    }
}
