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
package me.toidicakhia.extension.locket.extra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import me.toidicakhia.extension.locket.ui.LocketSplitPane;
import me.toidicakhia.extension.shared.reflect.Reflect;
import me.toidicakhia.extension.shared.reflect.TestReflect;
import org.junit.jupiter.api.Test;

final class LocketExtraDialogTest {

    private interface StubNode {
        ViewParent getStubParent();
        void setStubParent(ViewParent parent);
    }

    private static final LocketExtraDialog.ParentResolver STUB_PARENTS =
            view -> view instanceof StubNode ? ((StubNode) view).getStubParent() : null;

    private static final class StubView extends View implements StubNode {
        ViewParent parent;
        int visibility = View.VISIBLE;
        Map<Integer, Object> tags;

        StubView() {
            super(null);
        }

        @Override
        public ViewParent getStubParent() {
            return parent;
        }

        @Override
        public void setStubParent(ViewParent parent) {
            this.parent = parent;
        }

        @Override
        public int getVisibility() {
            return visibility;
        }

        @Override
        public void setVisibility(int visibility) {
            this.visibility = visibility;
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
    }

    private static final class StubTextView extends TextView implements StubNode {
        ViewParent parent;
        CharSequence text = "";

        StubTextView() {
            super(null);
        }

        @Override
        public ViewParent getStubParent() {
            return parent;
        }

        @Override
        public void setStubParent(ViewParent parent) {
            this.parent = parent;
        }

        @Override
        public void setText(CharSequence text, BufferType type) {
            this.text = text;
        }

        @Override
        public CharSequence getText() {
            return text;
        }
    }

    private static final class StubFrameLayout extends FrameLayout implements StubNode {
        ViewParent parent;
        List<View> children;

        StubFrameLayout() {
            super(null);
        }

        @Override
        public ViewParent getStubParent() {
            return parent;
        }

        @Override
        public void setStubParent(ViewParent parent) {
            this.parent = parent;
        }

        @Override
        public void addView(View child) {
            attachChild(this, children, child);
        }

        @Override
        public void removeView(View child) {
            detachChild(children, child);
        }

        @Override
        public void removeAllViews() {
            detachAllChildren(children);
        }

        @Override
        public int getChildCount() {
            return children.size();
        }

        @Override
        public View getChildAt(int index) {
            return children.get(index);
        }
    }

    private static final class StubLinearLayout extends LinearLayout implements StubNode {
        ViewParent parent;
        List<View> children;
        Map<Integer, Object> tags;

        StubLinearLayout() {
            super(null);
        }

        @Override
        public ViewParent getStubParent() {
            return parent;
        }

        @Override
        public void setStubParent(ViewParent parent) {
            this.parent = parent;
        }

        @Override
        public void addView(View child) {
            attachChild(this, children, child);
        }

        @Override
        public void removeView(View child) {
            detachChild(children, child);
        }

        @Override
        public void removeAllViews() {
            detachAllChildren(children);
        }

        @Override
        public int getChildCount() {
            return children.size();
        }

        @Override
        public View getChildAt(int index) {
            return children.get(index);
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
    }

    private static final class StubScrollView extends ScrollView implements StubNode {
        ViewParent parent;
        List<View> children;

        StubScrollView() {
            super(null);
        }

        @Override
        public ViewParent getStubParent() {
            return parent;
        }

        @Override
        public void setStubParent(ViewParent parent) {
            this.parent = parent;
        }

        @Override
        public void addView(View child) {
            attachChild(this, children, child);
        }

        @Override
        public void removeView(View child) {
            detachChild(children, child);
        }

        @Override
        public void removeAllViews() {
            detachAllChildren(children);
        }

        @Override
        public int getChildCount() {
            return children.size();
        }

        @Override
        public View getChildAt(int index) {
            return children.get(index);
        }
    }

    private static void attachChild(ViewGroup parent, List<View> children, View child) {
        if (((StubNode) child).getStubParent() != null) {
            throw new IllegalStateException(
                    "The specified child already has a parent. You must call removeView() on the child's parent first.");
        }
        ((StubNode) child).setStubParent(parent);
        children.add(child);
    }

    private static void detachChild(List<View> children, View child) {
        if (children.remove(child)) {
            ((StubNode) child).setStubParent(null);
        }
    }

    private static void detachAllChildren(List<View> children) {
        for (View child : children) {
            ((StubNode) child).setStubParent(null);
        }
        children.clear();
    }

    private static StubView newStubView(int visibility) {
        StubView v = TestReflect.allocateInstance(StubView.class);
        v.visibility = visibility;
        v.tags = new HashMap<>();
        return v;
    }

    private static StubTextView newStubTextView(String text) {
        StubTextView tv = TestReflect.allocateInstance(StubTextView.class);
        tv.text = text;
        return tv;
    }

    private static StubFrameLayout newStubFrameLayout() {
        StubFrameLayout fl = TestReflect.allocateInstance(StubFrameLayout.class);
        fl.children = new ArrayList<>();
        return fl;
    }

    private static StubLinearLayout newStubLinearLayout() {
        StubLinearLayout ll = TestReflect.allocateInstance(StubLinearLayout.class);
        ll.children = new ArrayList<>();
        ll.tags = new HashMap<>();
        return ll;
    }

    private static StubScrollView newStubScrollView() {
        StubScrollView sv = TestReflect.allocateInstance(StubScrollView.class);
        sv.children = new ArrayList<>();
        return sv;
    }

    private static boolean containsDescendant(View root, View target) {
        if (root == target) {
            return true;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsDescendant(group.getChildAt(i), target)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasAncestor(View leaf, View expectedAncestor) {
        ViewParent p = STUB_PARENTS.parentOf(leaf);
        while (p != null) {
            if (p == expectedAncestor) {
                return true;
            }
            p = p instanceof View ? STUB_PARENTS.parentOf((View) p) : null;
        }
        return false;
    }

    @Test
    void rotationReparentingKeepsPickerCapturedChipLiveAcrossPortraitAndSplitTransitions() throws Exception {
        int keyMaster = (Integer) Reflect.declaredField(LocketSplitPane.class, "KEY_MASTER").get(null);
        int keyListPane = (Integer) Reflect.declaredField(LocketSplitPane.class, "KEY_LIST_PANE").get(null);

        LocketExtraDialog dialog = TestReflect.allocateInstance(LocketExtraDialog.class);
        StubFrameLayout backdrop = newStubFrameLayout();
        StubLinearLayout dragHandle = newStubLinearLayout();
        StubTextView headerStatusPill = newStubTextView("LIVE");
        dragHandle.addView(headerStatusPill);
        StubLinearLayout searchBar = newStubLinearLayout();
        StubView restartBanner = newStubView(View.GONE);
        StubView pausedBanner = newStubView(View.GONE);
        StubScrollView contentScroll = newStubScrollView();
        StubLinearLayout content = newStubLinearLayout();
        StubLinearLayout card = newStubLinearLayout();
        StubLinearLayout row = newStubLinearLayout();
        StubTextView uiDensityChip = newStubTextView("System");
        row.addView(uiDensityChip);
        card.addView(row);
        content.addView(card);
        contentScroll.addView(content);

        Reflect.declaredField(dialog.getClass().getSuperclass(), "backdropView").set(dialog, backdrop);
        dialog.dragHandleView = dragHandle;
        dialog.searchBarView = searchBar;
        dialog.headerStatusPill = headerStatusPill;
        dialog.restartBanner = restartBanner;
        dialog.pausedBanner = pausedBanner;
        dialog.contentScrollView = contentScroll;

        // 1. Initial portrait (1-pane) mount.
        StubLinearLayout portraitSheet = newStubLinearLayout();
        StubView portraitCategoryBar = newStubView(View.VISIBLE);
        dialog.reparentPreservedViews(portraitSheet, portraitSheet, portraitSheet, portraitCategoryBar, false,
                STUB_PARENTS);

        assertSame(portraitSheet, dialog.sheetContainer);
        assertEquals(1, backdrop.getChildCount());
        assertSame(portraitSheet, backdrop.getChildAt(0));
        assertEquals(6, portraitSheet.getChildCount());
        assertSame(dragHandle, portraitSheet.getChildAt(0));
        assertSame(searchBar, portraitSheet.getChildAt(1));
        assertSame(portraitCategoryBar, portraitSheet.getChildAt(2));
        assertSame(restartBanner, portraitSheet.getChildAt(3));
        assertSame(pausedBanner, portraitSheet.getChildAt(4));
        assertSame(contentScroll, portraitSheet.getChildAt(5));
        assertEquals(Boolean.TRUE, portraitSheet.getTag(keyMaster));
        assertNull(portraitSheet.getTag(keyListPane));
        assertTrue(containsDescendant(dialog.sheetContainer, uiDensityChip));

        // Open a picker BEFORE rotation — its onSave lambda captures the TextView chip instance.
        final TextView pickerCapturedChip = uiDensityChip;
        Runnable openPickerSave = () -> {
            pickerCapturedChip.setText("Compact", TextView.BufferType.NORMAL);
            dialog.restartBanner.setVisibility(View.VISIBLE);
        };

        // 2. Rotate to landscape (2-pane split) while picker stays open.
        StubLinearLayout splitSheet = newStubLinearLayout();
        StubLinearLayout listPane = newStubLinearLayout();
        StubView divider = newStubView(View.VISIBLE);
        StubLinearLayout settingsPane = newStubLinearLayout();
        splitSheet.addView(listPane);
        splitSheet.addView(divider);
        splitSheet.addView(settingsPane);
        StubView landscapeCategoryList = newStubView(View.VISIBLE);

        dialog.reparentPreservedViews(splitSheet, listPane, settingsPane, landscapeCategoryList, true, STUB_PARENTS);

        assertSame(splitSheet, dialog.sheetContainer);
        assertEquals(1, backdrop.getChildCount());
        assertSame(splitSheet, backdrop.getChildAt(0));
        assertNull(portraitSheet.getStubParent());
        assertEquals(Boolean.TRUE, splitSheet.getTag(keyMaster));
        assertSame(listPane, splitSheet.getTag(keyListPane));

        // Preserved views are cleanly detached from the old sheet and mounted into the 2-pane split shell.
        assertEquals(3, listPane.getChildCount());
        assertSame(dragHandle, listPane.getChildAt(0));
        assertSame(searchBar, listPane.getChildAt(1));
        assertSame(landscapeCategoryList, listPane.getChildAt(2));

        assertEquals(3, settingsPane.getChildCount());
        assertSame(restartBanner, settingsPane.getChildAt(0));
        assertSame(pausedBanner, settingsPane.getChildAt(1));
        assertSame(contentScroll, settingsPane.getChildAt(2));

        assertFalse(containsDescendant(portraitSheet, pickerCapturedChip));
        assertTrue(containsDescendant(dialog.sheetContainer, pickerCapturedChip));
        assertTrue(hasAncestor(pickerCapturedChip, settingsPane));
        assertTrue(hasAncestor(pickerCapturedChip, splitSheet));
        assertTrue(hasAncestor(pickerCapturedChip, backdrop));
        assertTrue(containsDescendant(dialog.sheetContainer, headerStatusPill));

        // Saving from the still-open picker AFTER rotation updates the live visible chip and restart banner.
        openPickerSave.run();
        assertEquals("Compact", uiDensityChip.getText());
        assertEquals(View.VISIBLE, dialog.restartBanner.getVisibility());
        assertTrue(containsDescendant(dialog.sheetContainer, dialog.restartBanner));

        // 3. Rotate back to portrait (1-pane) and verify chip remains attached and live.
        StubLinearLayout portraitSheet2 = newStubLinearLayout();
        StubView portraitCategoryBar2 = newStubView(View.VISIBLE);
        dialog.reparentPreservedViews(portraitSheet2, portraitSheet2, portraitSheet2, portraitCategoryBar2, false,
                STUB_PARENTS);

        assertSame(portraitSheet2, dialog.sheetContainer);
        assertEquals(1, backdrop.getChildCount());
        assertSame(portraitSheet2, backdrop.getChildAt(0));
        assertNull(splitSheet.getStubParent());
        assertEquals(Boolean.TRUE, portraitSheet2.getTag(keyMaster));
        assertNull(portraitSheet2.getTag(keyListPane));
        assertEquals(6, portraitSheet2.getChildCount());
        assertSame(dragHandle, portraitSheet2.getChildAt(0));
        assertSame(searchBar, portraitSheet2.getChildAt(1));
        assertSame(portraitCategoryBar2, portraitSheet2.getChildAt(2));
        assertSame(restartBanner, portraitSheet2.getChildAt(3));
        assertSame(pausedBanner, portraitSheet2.getChildAt(4));
        assertSame(contentScroll, portraitSheet2.getChildAt(5));
        assertFalse(containsDescendant(splitSheet, pickerCapturedChip));
        assertTrue(containsDescendant(dialog.sheetContainer, pickerCapturedChip));
        assertTrue(hasAncestor(pickerCapturedChip, portraitSheet2));
        assertTrue(hasAncestor(pickerCapturedChip, backdrop));

        pickerCapturedChip.setText("360 DPI", TextView.BufferType.NORMAL);
        assertEquals("360 DPI", uiDensityChip.getText());
    }

    @Test
    void rebuildForRotationReparentsInsteadOfRebuildingSettingsHierarchy() throws Exception {
        String src = Files.readString(
                Paths.get("src/main/java/me/toidicakhia/extension/locket/extra/LocketExtraDialog.java"),
                StandardCharsets.UTF_8).replace("\r\n", "\n");
        int start = src.indexOf("private void rebuildForRotation()");
        assertTrue(start >= 0, "Expected rebuildForRotation() in LocketExtraDialog");
        int nextMethod = src.indexOf("private void reapplyChildDialogInsets()", start);
        assertTrue(nextMethod > start, "Expected reapplyChildDialogInsets() after rebuildForRotation()");
        String body = src.substring(start, nextMethod);

        assertFalse(body.contains("buildUi("),
                "rebuildForRotation() must reparent live views instead of calling buildUi()");
        assertTrue(body.contains("isSwipeDismissing()"),
                "rebuildForRotation() must finish dismissal instead of remounting during a swipe-to-dismiss animation");
        assertTrue(body.contains("mountSheetContainer("),
                "rebuildForRotation() must remount preserved views into a newly oriented sheet container");
        assertTrue(body.contains("applySheetInsets()"),
                "rebuildForRotation() must reapply sheet insets after remounting");
        assertTrue(body.contains("reapplyChildDialogInsets()"),
                "rebuildForRotation() must reapply open child dialog insets after rotation");
        assertTrue(body.contains("refreshCategoryChipStyles()"),
                "rebuildForRotation() must refresh category chip styles");
        assertFalse(src.contains(".getDecorView()."),
                "LocketExtraDialog must never chain .getDecorView(). without null-checking");
    }
}
