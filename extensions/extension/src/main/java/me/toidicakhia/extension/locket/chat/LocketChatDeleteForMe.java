/*
 * Copyright (C) 2026 toidicakhia
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package me.toidicakhia.extension.locket.chat;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import kotlin.jvm.functions.Function2;
import kotlin.jvm.functions.Function0;
import me.toidicakhia.extension.locket.LocketSettings;
import me.toidicakhia.extension.locket.LocketStrings;
import me.toidicakhia.extension.locket.debug.LocketLogger;
import me.toidicakhia.extension.locket.extra.LocketExtraEntry;
import me.toidicakhia.extension.locket.settings.LocketPreferences;
import me.toidicakhia.extension.locket.ui.LocketModal;
import me.toidicakhia.extension.locket.ui.LocketUiKit;
import me.toidicakhia.extension.shared.reflect.Reflect;
import me.toidicakhia.extension.shared.reflect.ReflectConstructor;
import me.toidicakhia.extension.shared.reflect.ReflectField;
import me.toidicakhia.extension.shared.reflect.ReflectMethod;

/**
 * Local "Delete for me": hides selected direct and group chat messages on this device across
 * state reloads. Nothing is sent to Locket's servers; other members keep the messages.
 */
@SuppressWarnings("unused")
public final class LocketChatDeleteForMe {
    private static final String TAG = "LocketDeleteForMe";
    private static final String PREFERENCES_KEY = "locket_extra_deleted_messages";
    private static final String TIMES_KEY = "locket_extra_deleted_message_times";
    private static final String ENTRY_SEPARATOR = "\n";
    private static final String ACTION_ID = "delete_for_me";
    private static final String ACTION_ICON_NAME = "action_delete";
    private static final int ACTION_ICON_FALLBACK = 0x7f070067;
    private static final int DIRECT_STATE_MASK = 524286;
    private static final int GROUP_STATE_MASK = 509;
    private static final int DIRECT_INBOX_COPY_MASK = 20;
    private static final int MAX_GROUP_LATEST = 512;
    private static final String HIDDEN_PREVIEW_KEY = "locket.delete_for_me_hidden_preview";
    private static final String HIDDEN_PREVIEW_FALLBACK = "Message hidden";

    private static volatile WeakReference<Object> activeDirectVm = new WeakReference<>(null);
    private static volatile WeakReference<Object> activeGroupVm = new WeakReference<>(null);
    private static volatile WeakReference<Object> inboxVm = new WeakReference<>(null);
    private static final Map<String, String> GROUP_LATEST = Collections.synchronizedMap(
            new LinkedHashMap<String, String>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
                    return size() > MAX_GROUP_LATEST;
                }
            });
    private static final Map<Object, Boolean> MASKED_LATEST =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile boolean unitResolved;
    private static volatile Object unitValue;

    private LocketChatDeleteForMe() {}

    /** Hooked at the start of the inbox state builder (`e68.j()`) to remember the inbox ViewModel. */
    public static void captureInboxVm(Object vm) {
        if (vm != null) inboxVm = new WeakReference<>(vm);
    }

    /**
     * Hooked at the start of the direct inbox state constructor (`Lkg4.<init>`): replaces the
     * latest-message preview of conversations whose newest message was hidden for this device.
     */
    public static Object maskDirectInbox(Object listObj) {
        try {
            if (!(listObj instanceof List<?>) || !LocketSettings.DELETE_FOR_ME.isActive()) return listObj;
            ArrayList<Object> masked = maskedDirectList((List<?>) listObj, loadEntries());
            return masked != null ? masked : listObj;
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not mask direct inbox previews", error);
            return listObj;
        }
    }

    /**
     * Hooked before the direct inbox collector stores a new `kg4` state (`La68;->a`): the
     * repository flow keeps emitting the raw state, so mask its preview list on every emit.
     */
    public static Object maskDirectInboxState(Object state) {
        try {
            if (state == null || !LocketSettings.DELETE_FOR_ME.isActive()) return state;
            Object list = fieldValue(state, "a");
            if (!(list instanceof List<?>)) return state;
            ArrayList<Object> masked = maskedDirectList((List<?>) list, loadEntries());
            if (masked == null) return state;
            Object copy = copyDirectInboxState(state, masked);
            return copy != null ? copy : state;
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not mask direct inbox state", error);
            return state;
        }
    }

    /**
     * Hooked at the start of the group inbox row constructor (`Lk68.<init>`): replaces the
     * preview text when the group's newest message was hidden for this device.
     */
    public static String maskGroupPreview(String groupId, String preview) {
        String safePreview = preview == null ? "" : preview;
        try {
            if (!LocketSettings.DELETE_FOR_ME.isActive() || groupId == null || groupId.isEmpty()) {
                return safePreview;
            }
            String latestId;
            synchronized (GROUP_LATEST) {
                latestId = GROUP_LATEST.get(groupId);
            }
            if (latestId == null || latestId.isEmpty()) return safePreview;
            Set<String> hidden = loadEntries();
            if (hidden == null || hidden.isEmpty()) return safePreview;
            return hidden.contains(entryKey(groupId, latestId)) ? hiddenPreview() : safePreview;
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not mask group inbox preview", error);
            return safePreview;
        }
    }

    /**
     * Hooked at the start of the group record mapper (`Lm7f.X`) to remember each group's newest
     * message id so the group inbox preview can be matched against hidden messages.
     */
    public static void rememberGroupLatest(Object groupDoc, String groupId, boolean cleared) {
        try {
            if (groupId == null || groupId.isEmpty()) return;
            boolean active = LocketSettings.DELETE_FOR_ME.isActive();
            String latestId = null;
            if (active && !cleared && groupDoc != null) {
                Object last = fieldValue(groupDoc, "g");
                if (last != null) latestId = readString(last, "a");
            }
            synchronized (GROUP_LATEST) {
                if (latestId == null || latestId.isEmpty()) {
                    GROUP_LATEST.remove(groupId);
                } else {
                    GROUP_LATEST.put(groupId, latestId);
                }
            }
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not remember group latest message", error);
        }
    }

    /** Hooked on the direct conversation composable to remember the visible chat ViewModel. */
    public static void captureDirectVm(Object vm) {
        if (vm != null) activeDirectVm = new WeakReference<>(vm);
    }

    /** Hooked on the group conversation composable to remember the visible chat ViewModel. */
    public static void captureGroupVm(Object vm) {
        if (vm != null) activeGroupVm = new WeakReference<>(vm);
    }

    /**
     * Hooked at the start of the direct state transform (`Ltf4.n(Ldg4;)Ldg4;`).
     *
     * @param vm    direct chat ViewModel (`Ltf4`)
     * @param state direct conversation state (`Ldg4`)
     */
    public static Object filterDirectState(Object vm, Object state) {
        try {
            if (!LocketSettings.DELETE_FOR_ME.isActive() || vm == null || state == null) return state;
            captureDirectVm(vm);
            String conversationId = readString(vm, "e");
            if (conversationId == null || conversationId.isEmpty()) return state;
            return filterState(state, "a", conversationId);
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not filter direct chat state", error);
            return state;
        }
    }

    /**
     * Hooked at the start of the group state transform (`Ld87.q(Lz07;)Lz07;`).
     *
     * @param vm    group chat ViewModel (`Ld87`)
     * @param state group conversation state (`Lz07`)
     */
    public static Object filterGroupState(Object vm, Object state) {
        try {
            if (!LocketSettings.DELETE_FOR_ME.isActive() || vm == null || state == null) return state;
            captureGroupVm(vm);
            String groupId = readString(vm, "b");
            if (groupId == null || groupId.isEmpty()) return state;
            return filterState(state, "b", groupId);
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not filter group chat state", error);
            return state;
        }
    }

    /**
     * Hooked before the direct message action groups are handed to the message action sheet
     * (`zz9.b`). Locket's sheet takes a list of action groups (`List<List<qz9>>`), so the
     * extra "Delete message" action is appended as its own group. The stock `unsend` action's
     * click is captured from the same list so the popup can offer "Delete for both sides" for
     * the user's own messages.
     */
    @SuppressWarnings("unchecked")
    public static List<Object> decorateDirectMenu(List<?> list, Object message, Object actionCallback) {
        List<Object> original = (List<Object>) list;
        try {
            if (!LocketSettings.DELETE_FOR_ME.isActive() || list == null || message == null) {
                return original;
            }
            String messageId = messageId(message);
            if (messageId == null || messageId.isEmpty()) return original;
            Object vm = directVmFromCallback(actionCallback);
            if (vm == null) vm = activeDirectVm.get();
            if (vm == null) return original;
            String conversationId = readString(vm, "e");
            if (conversationId == null || conversationId.isEmpty()) return original;
            String ownUid = readString(vm, "c");
            String senderUid = readString(message, "b");
            boolean own = ownUid != null && !ownUid.isEmpty() && ownUid.equals(senderUid);
            Object unsendClick = own ? findActionClick(list, "unsend") : null;
            Object action = buildAction(
                    message.getClass().getClassLoader(),
                    new DirectDeleteClick(new WeakReference<>(vm), conversationId, messageId, own,
                            unsendClick));
            if (action == null) return original;
            ArrayList<Object> decorated = new ArrayList<>(list);
            decorated.add(Collections.singletonList(action));
            return decorated;
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not decorate direct chat menu", error);
            return original;
        }
    }

    /**
     * Hooked before the group message action list is snapshotted. Appends the "Delete message"
     * action for non-system messages into the mutable list builder, remembering the screen's
     * `messageAction` callback so own messages can be deleted for both sides.
     */
    public static void addGroupAction(Object builder, Object message, Object actionCallback) {
        try {
            if (!LocketSettings.DELETE_FOR_ME.isActive()) return;
            if (!(builder instanceof List<?>) || message == null || isSystem(message)) return;
            String messageId = messageId(message);
            if (messageId == null || messageId.isEmpty()) return;
            Object vm = activeGroupVm.get();
            if (vm == null) return;
            String groupId = readString(vm, "b");
            if (groupId == null || groupId.isEmpty()) return;
            Object deleteCallback = isOwnGroupMessage(message) && actionCallback instanceof Function2
                    ? actionCallback : null;
            Object action = buildAction(
                    message.getClass().getClassLoader(),
                    new GroupDeleteClick(new WeakReference<>(vm), groupId, messageId, deleteCallback));
            if (action == null) return;
            @SuppressWarnings("unchecked")
            List<Object> actions = (List<Object>) builder;
            actions.add(action);
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not add group delete-for-me action", error);
        }
    }

    /** Finds the click callback of an action with the given id inside the action groups list. */
    static Object findActionClick(Object actionGroups, String actionId) {
        if (!(actionGroups instanceof List<?>) || actionId == null) return null;
        for (Object group : (List<?>) actionGroups) {
            if (!(group instanceof List<?>)) continue;
            for (Object action : (List<?>) group) {
                if (action == null) continue;
                Object id = fieldValue(action, "a");
                if (!actionId.equals(id)) continue;
                Object click = fieldValue(action, "f");
                if (click instanceof Function0<?>) return click;
            }
        }
        return null;
    }

    static boolean isOwnGroupMessage(Object message) {
        if (message == null) return false;
        try {
            Object own = fieldValue(message, "e");
            Object system = fieldValue(message, "f");
            return Boolean.TRUE.equals(own) && !Boolean.TRUE.equals(system);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Shows the delete popup: hide the message only on this device, or delete it for both
     * sides when the message is the user's own and server deletion is available.
     */
    static void showDeleteChoice(Runnable deleteForMe, Runnable deleteForBoth) {
        Activity activity = LocketExtraEntry.getResumedActivity();
        if (activity == null || !LocketUiKit.isActivityAlive(activity)) {
            if (deleteForMe != null) deleteForMe.run();
            return;
        }
        try {
            String prompt = LocketStrings.t("locket.delete_message_prompt");
            if (deleteForBoth == null) {
                prompt = prompt + "\n\n" + LocketStrings.t("locket.delete_for_both_unavailable");
            }
            LocketModal modal = new LocketModal(activity,
                    LocketStrings.t("locket.delete_message_title"), prompt);
            modal.addAction(LocketStrings.t("locket.delete_for_me_only_option"),
                    LocketUiKit.BUTTON_OUTLINED, deleteForMe);
            if (deleteForBoth != null) {
                modal.addAction(LocketStrings.t("locket.delete_for_both_option"),
                        LocketUiKit.BUTTON_DANGER, deleteForBoth);
            }
            modal.addAction(LocketStrings.t("locket.cancel"), LocketUiKit.BUTTON_TEXT_SECONDARY, null);
            modal.show();
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not show delete options popup", error);
            if (deleteForMe != null) deleteForMe.run();
        }
    }

    /**
     * Hides every cached copy of a message for this conversation and emits a filtered state
     * so the open chat updates immediately.
     */
    static void hideAndRefreshDirect(Object vm, String conversationId, String messageId) {
        if (conversationId == null || conversationId.isEmpty() || messageId == null || messageId.isEmpty()) return;
        // The inbox preview only carries the latest message timestamp, not its id. Remember the
        // timestamp of this message so the chat list can mask the preview when it is the newest.
        long timestampMs = findDirectMessageTimestamp(vm, messageId);
        hideEntry(conversationId, messageId);
        if (timestampMs > 0L) recordHiddenTime(conversationId, timestampMs);
        refreshDirect(vm);
        refreshInbox();
    }

    /** Finds a direct message's timestamp in the open conversation state before it is filtered. */
    private static long findDirectMessageTimestamp(Object vm, String messageId) {
        if (vm == null || messageId == null) return 0L;
        try {
            ReflectField flowField = Reflect.findDeclaredField(vm.getClass(), "g");
            if (flowField == null) return 0L;
            Object flow = flowField.get(vm);
            if (flow == null) return 0L;
            Object current = Reflect.findMethod(flow.getClass(), "getValue").invoke(flow);
            if (current == null) return 0L;
            Object state = fieldValue(current, "a");
            if (state == null) return 0L;
            Object messages = fieldValue(state, "a");
            if (!(messages instanceof List<?>)) return 0L;
            for (Object message : (List<?>) messages) {
                if (messageId.equals(messageId(message))) {
                    return timestampMillis(fieldValue(message, "d"));
                }
            }
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not read direct message timestamp", error);
        }
        return 0L;
    }

    /** Reads a Locket 2.6.2 timestamp (`xj4`: seconds in `a`, nanos in `b`) as epoch millis. */
    static long timestampMillis(Object time) {
        if (time == null) return 0L;
        try {
            if (time instanceof Number) return ((Number) time).longValue();
            ReflectField secondsField = Reflect.findDeclaredField(time.getClass(), "a");
            ReflectField nanosField = Reflect.findDeclaredField(time.getClass(), "b");
            if (secondsField == null) return 0L;
            Object secondsValue = secondsField.get(time);
            if (!(secondsValue instanceof Number)) return 0L;
            long seconds = ((Number) secondsValue).longValue();
            long nanos = 0L;
            if (nanosField != null) {
                Object nanosValue = nanosField.get(time);
                if (nanosValue instanceof Number) nanos = ((Number) nanosValue).longValue();
            }
            return seconds * 1000L + nanos / 1_000_000L;
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    static void recordHiddenTime(String conversationId, long timestampMs) {
        if (conversationId == null || conversationId.isEmpty() || timestampMs <= 0L) return;
        try {
            SharedPreferences preferences = LocketPreferences.get();
            if (preferences == null) return;
            Set<String> stored = preferences.getStringSet(TIMES_KEY, null);
            HashSet<String> next = stored == null ? new HashSet<>() : new HashSet<>(stored);
            if (!next.add(entryKey(conversationId, Long.toString(timestampMs)))) return;
            preferences.edit().putStringSet(TIMES_KEY, next).apply();
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not save hidden message timestamp", error);
        }
    }

    static Set<String> loadHiddenTimes() {
        try {
            SharedPreferences preferences = LocketPreferences.get();
            if (preferences == null) return null;
            return preferences.getStringSet(TIMES_KEY, null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static void hideAndRefreshGroup(Object vm, String groupId, String messageId) {
        if (groupId == null || groupId.isEmpty() || messageId == null || messageId.isEmpty()) return;
        hideEntry(groupId, messageId);
        refreshGroup(vm);
        refreshInbox();
    }

    /**
     * Rebuilds the inbox list so a hidden newest message no longer shows in the chat list.
     * Direct rows are rebuilt from the masked inbox state; group rows are rebuilt through the
     * patched `K68` constructor, which consults {@link #maskGroupPreview}.
     */
    private static void refreshInbox() {
        Object vm = inboxVm.get();
        if (vm == null) return;
        try {
            ReflectField stateField = Reflect.findDeclaredField(vm.getClass(), "u");
            if (stateField != null) {
                Object state = stateField.get(vm);
                if (state != null) {
                    Object list = fieldValue(state, "a");
                    if (list instanceof List<?>) {
                        ArrayList<Object> masked = maskedDirectList((List<?>) list, loadEntries());
                        if (masked != null) {
                            Object copy = copyDirectInboxState(state, masked);
                            if (copy != null) stateField.set(vm, copy);
                        }
                    }
                }
            }
            ReflectMethod rebuild = Reflect.findDeclaredMethod(vm.getClass(), "j");
            if (rebuild != null) rebuild.invoke(vm);
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not refresh inbox previews", error);
        }
    }

    private static Object copyDirectInboxState(Object state, ArrayList<Object> masked) {
        try {
            Class<?> stateClass = state.getClass();
            ReflectMethod copy = Reflect.findDeclaredMethod(stateClass, "a",
                    stateClass, ArrayList.class, int.class);
            if (copy == null) return null;
            return copy.invoke(null, state, masked, DIRECT_INBOX_COPY_MASK);
        } catch (Throwable error) {
            return null;
        }
    }

    /** Returns a copy of the direct inbox list with hidden newest messages masked, or null when unchanged. */
    static ArrayList<Object> maskedDirectList(List<?> list, Set<String> hidden) {
        if (list == null || list.isEmpty()) return null;
        ArrayList<Object> masked = null;
        for (int index = 0; index < list.size(); index++) {
            Object item = list.get(index);
            Object replacement = maskedDirectItem(item, hidden);
            if (replacement != item) {
                if (masked == null) {
                    masked = new ArrayList<>(list.size());
                    for (int copy = 0; copy < index; copy++) {
                        masked.add(list.get(copy));
                    }
                }
                masked.add(replacement);
            } else if (masked != null) {
                masked.add(item);
            }
        }
        return masked;
    }

    private static Object maskedDirectItem(Object item, Set<String> hidden) {
        if (item == null) return item;
        try {
            Object latest = fieldValue(item, "c");
            if (latest == null || MASKED_LATEST.containsKey(latest)) return item;
            String conversationId = readString(item, "a");
            if (conversationId == null || conversationId.isEmpty()) return item;
            // Locket 2.6.2 direct inbox summaries (xg4) store the literal "latest" in `a`, not
            // the message id (the id is only on the full xg4 used inside the conversation). The
            // newest message timestamp (`d`) is therefore the identifier this preview carries.
            String messageId = readString(latest, "a");
            boolean hiddenLatest = messageId != null && !messageId.isEmpty()
                    && hidden != null && hidden.contains(entryKey(conversationId, messageId));
            if (!hiddenLatest) {
                long latestTime = timestampMillis(fieldValue(latest, "d"));
                if (latestTime <= 0L) return item;
                Set<String> times = loadHiddenTimes();
                hiddenLatest = times != null && times.contains(entryKey(conversationId, Long.toString(latestTime)));
            }
            if (!hiddenLatest) return item;

            Class<?> latestClass = latest.getClass();
            Object maskedLatest = buildMaskedLatest(latest, latestClass);
            if (maskedLatest == null) return item;
            Object peerUid = fieldValue(item, "b");
            Object unread = fieldValue(item, "d");
            Object isRead = fieldValue(item, "e");
            Object alerts = fieldValue(item, "f");
            if (!(peerUid instanceof String) || !(unread instanceof Long) || !(isRead instanceof Boolean)) {
                return item;
            }
            ReflectConstructor copyCtor = Reflect.findConstructor(item.getClass(),
                    String.class, String.class, latestClass, long.class, boolean.class, ArrayList.class);
            if (copyCtor == null) return item;
            @SuppressWarnings("unchecked")
            ArrayList<Object> alertList = alerts instanceof ArrayList<?>
                    ? (ArrayList<Object>) alerts : new ArrayList<>();
            Object copy = copyCtor.newInstance(conversationId, peerUid, maskedLatest, (Long) unread,
                    (Boolean) isRead, alertList);
            if (copy == null) return item;
            MASKED_LATEST.put(maskedLatest, Boolean.TRUE);
            return copy;
        } catch (Throwable error) {
            return item;
        }
    }

    private static Object buildMaskedLatest(Object latest, Class<?> latestClass) {
        try {
            ReflectField idField = Reflect.findDeclaredField(latestClass, "a");
            ReflectField senderField = Reflect.findDeclaredField(latestClass, "b");
            ReflectField timeField = Reflect.findDeclaredField(latestClass, "d");
            ReflectField reactionsField = Reflect.findDeclaredField(latestClass, "h");
            ReflectField replyField = Reflect.findDeclaredField(latestClass, "i");
            if (idField == null || senderField == null || timeField == null
                    || reactionsField == null || replyField == null) return null;
            Object id = idField.get(latest);
            Object sender = senderField.get(latest);
            Object time = timeField.get(latest);
            Object reactions = reactionsField.get(latest);
            if (!(id instanceof String) || !(sender instanceof String)
                    || time == null || reactions == null) return null;
            ReflectConstructor ctor = Reflect.findConstructor(latestClass,
                    String.class, String.class, String.class, timeField.getType(),
                    String.class, String.class, String.class, List.class,
                    replyField.getType(), boolean.class, boolean.class);
            if (ctor == null) return null;
            return ctor.newInstance(id, sender, hiddenPreview(), time, null, null, null, reactions,
                    null, false, false);
        } catch (Throwable error) {
            return null;
        }
    }

    static String hiddenPreview() {
        try {
            String label = LocketStrings.t(HIDDEN_PREVIEW_KEY);
            if (label != null && !label.isEmpty() && !HIDDEN_PREVIEW_KEY.equals(label)) return label;
        } catch (Throwable ignored) {
        }
        return HIDDEN_PREVIEW_FALLBACK;
    }

    private static void refreshDirect(Object vm) {
        if (vm == null) return;
        try {
            ReflectField flowField = Reflect.findDeclaredField(vm.getClass(), "g");
            if (flowField == null) return;
            Object flow = flowField.get(vm);
            if (flow == null) return;
            Object current = Reflect.findMethod(flow.getClass(), "getValue").invoke(flow);
            if (current == null) return;
            ReflectField stateField = Reflect.findDeclaredField(current.getClass(), "a");
            Object state = stateField == null ? null : stateField.get(current);
            if (state == null) return;
            Object filtered = filterDirectState(vm, state);
            if (filtered == state) return;
            Class<?> qiClass = current.getClass();
            ReflectMethod copy = Reflect.findMethodMatching(qiClass, "a",
                    (Predicate<ReflectMethod>) method -> method.isStatic() && method.getParameterCount() == 21
                            && method.getReturnType() == qiClass);
            if (copy == null) return;
            Object updated = copy.invoke(null, current, filtered, null, null, false, null, false, false, false,
                    false, null, null, false, false, null, null, null, null, null, null, DIRECT_STATE_MASK);
            Reflect.method(flow.getClass(), "m", Object.class, Object.class).invoke(flow, null, updated);
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not refresh direct chat state", error);
        }
    }

    private static void refreshGroup(Object vm) {
        if (vm == null) return;
        try {
            ReflectField flowField = Reflect.findDeclaredField(vm.getClass(), "o");
            if (flowField == null) return;
            Object flow = flowField.get(vm);
            if (flow == null) return;
            Object current = Reflect.findMethod(flow.getClass(), "getValue").invoke(flow);
            if (current == null) return;
            Object filtered = filterGroupState(vm, current);
            if (filtered == current) return;
            Reflect.method(flow.getClass(), "m", Object.class, Object.class).invoke(flow, null, filtered);
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not refresh group chat state", error);
        }
    }

    private static Object filterState(Object state, String listFieldName, String conversationId) {
        ReflectField messagesField = Reflect.findDeclaredField(state.getClass(), listFieldName);
        if (messagesField == null) return state;
        Object rawMessages = messagesField.get(state);
        if (!(rawMessages instanceof List<?>)) return state;
        ArrayList<Object> kept = filterMessages((List<?>) rawMessages, loadEntries(), conversationId);
        if (kept == null) return state;
        Class<?> stateClass = state.getClass();
        ReflectMethod copy = findStateCopy(stateClass);
        if (copy == null) return state;
        Object updated;
        if (copy.getParameterCount() == 2) {
            updated = copy.invoke(null, state, kept);
        } else {
            updated = copy.invoke(null, state, null, kept, null, null, false, false, GROUP_STATE_MASK);
        }
        return updated != null ? updated : state;
    }

    private static ReflectMethod findStateCopy(Class<?> stateClass) {
        if (stateClass == null) return null;
        if ("dg4".equals(stateClass.getName())) {
            return Reflect.findDeclaredMethod(stateClass, "a", stateClass, ArrayList.class);
        }
        if ("z07".equals(stateClass.getName())) {
            ReflectMethod exact = Reflect.findMethodMatching(stateClass, "a",
                    (Predicate<ReflectMethod>) method -> method.isStatic() && method.getParameterCount() == 8
                            && method.getReturnType() == stateClass);
            if (exact != null) return exact;
        }
        return Reflect.findMethodMatching(stateClass, "a",
                (Predicate<ReflectMethod>) method -> method.isStatic()
                        && (method.getParameterCount() == 2 || method.getParameterCount() == 8)
                        && method.getReturnType() == stateClass);
    }

    /** Returns the filtered list, or null when nothing was hidden. */
    static ArrayList<Object> filterMessages(List<?> messages, Set<String> hiddenEntries, String conversationId) {
        if (messages == null || messages.isEmpty() || hiddenEntries == null || hiddenEntries.isEmpty()
                || conversationId == null || conversationId.isEmpty()) {
            return null;
        }
        ArrayList<Object> kept = null;
        for (int index = 0; index < messages.size(); index++) {
            Object message = messages.get(index);
            String id = messageId(message);
            boolean hidden = id != null && !id.isEmpty() && hiddenEntries.contains(entryKey(conversationId, id));
            if (hidden) {
                if (kept == null) {
                    kept = new ArrayList<>(messages.size());
                    for (int copy = 0; copy < index; copy++) {
                        kept.add(messages.get(copy));
                    }
                }
            } else if (kept != null) {
                kept.add(message);
            }
        }
        return kept;
    }

    static boolean hideEntry(String conversationId, String messageId) {
        try {
            SharedPreferences preferences = LocketPreferences.get();
            if (preferences == null) return false;
            Set<String> stored = preferences.getStringSet(PREFERENCES_KEY, null);
            HashSet<String> next = stored == null ? new HashSet<>() : new HashSet<>(stored);
            if (!next.add(entryKey(conversationId, messageId))) return false;
            preferences.edit().putStringSet(PREFERENCES_KEY, next).apply();
            return true;
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not save hidden message", error);
            return false;
        }
    }

    static Set<String> loadEntries() {
        try {
            SharedPreferences preferences = LocketPreferences.get();
            if (preferences == null) return null;
            return preferences.getStringSet(PREFERENCES_KEY, null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static String entryKey(String conversationId, String messageId) {
        return conversationId + ENTRY_SEPARATOR + messageId;
    }

    static String messageId(Object message) {
        if (message == null) return null;
        try {
            ReflectField field = Reflect.findDeclaredField(message.getClass(), "a");
            Object value = field == null ? null : field.get(message);
            return value instanceof String ? (String) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isSystem(Object message) {
        try {
            ReflectField field = Reflect.findDeclaredField(message.getClass(), "f");
            return field != null && Boolean.TRUE.equals(field.get(message));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Object directVmFromCallback(Object callback) {
        if (callback == null) return null;
        try {
            ReflectField vmField = Reflect.findDeclaredField(callback.getClass(), "b");
            Object candidate = vmField == null ? null : vmField.get(callback);
            if (candidate == null) return null;
            if (Reflect.findDeclaredField(candidate.getClass(), "e") == null) return null;
            if (Reflect.findDeclaredField(candidate.getClass(), "g") == null) return null;
            return candidate;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String readString(Object target, String fieldName) {
        try {
            ReflectField field = Reflect.findDeclaredField(target.getClass(), fieldName);
            Object value = field == null ? null : field.get(target);
            return value instanceof String ? (String) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object fieldValue(Object target, String fieldName) {
        if (target == null) return null;
        try {
            ReflectField field = Reflect.findDeclaredField(target.getClass(), fieldName);
            return field == null ? null : field.get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object buildAction(ClassLoader loader, Function0<Object> click) {
        try {
            String label = LocketStrings.t("locket.delete_message_action");
            if (label == null || label.isEmpty() || label.equals("locket.delete_message_action")) {
                label = "Delete message";
            }
            Context context = LocketSettings.getAppContext();
            int icon = ACTION_ICON_FALLBACK;
            if (context != null) {
                try {
                    int resolved = context.getResources().getIdentifier(
                            ACTION_ICON_NAME, "drawable", context.getPackageName());
                    if (resolved != 0) icon = resolved;
                } catch (Throwable ignored) {
                }
            }
            Class<?> actionType = Reflect.findClass("qz9", loader);
            if (actionType == null) return null;
            ReflectConstructor constructor = Reflect.findConstructor(actionType,
                    String.class, int.class, String.class, boolean.class, boolean.class, Function0.class);
            if (constructor == null) return null;
            return constructor.newInstance(ACTION_ID, icon, label, true, true, click);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object resolveKotlinUnit() {
        if (unitResolved) return unitValue;
        Object resolved = null;
        try {
            Class<?> unitClass = Reflect.loadClass("kotlin.Unit");
            for (String name : new String[] {"a", "INSTANCE"}) {
                try {
                    ReflectField field = Reflect.findDeclaredField(unitClass, name);
                    if (field != null && field.isStatic() && unitClass.isAssignableFrom(field.getType())) {
                        resolved = field.get(null);
                        if (resolved != null) break;
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        unitValue = resolved;
        unitResolved = true;
        return resolved;
    }

    /**
     * Deletes one of the user's own direct messages for both sides through Locket's own
     * direct chat command pipeline: builds the DELETE request
     * (`Lih4(peerUid, Cf4.DELETE, conversationId, messageId, "")`) and runs the ViewModel's
     * send-command suspend method (`Ltf4.e`) in its coroutine scope.
     */
    static boolean deleteDirectForBoth(Object vm, String messageId) {
        if (vm == null || messageId == null || messageId.isEmpty()) return false;
        try {
            String peerUid = readString(vm, "d");
            String conversationId = readString(vm, "e");
            if (peerUid == null || conversationId == null) return false;
            ClassLoader loader = vm.getClass().getClassLoader();
            Object deleteType = findDeleteType(loader);
            if (deleteType == null) return false;
            Class<?> ih4Type = Reflect.loadClass("ih4", loader);
            if (ih4Type == null) return false;
            ReflectConstructor ctor = Reflect.findConstructor(ih4Type,
                    String.class, deleteType.getClass(), String.class, String.class, String.class);
            if (ctor == null) return false;
            Object request = ctor.newInstance(peerUid, deleteType, conversationId, messageId, "");
            if (request == null) return false;
            ReflectMethod send = Reflect.findMethodMatching(vm.getClass(), "e",
                    (Predicate<ReflectMethod>) method -> !method.isStatic() && method.getParameterCount() == 4
                            && method.getParameterTypes()[0] == ih4Type
                            && method.getParameterTypes()[3].getName().endsWith("fm3"));
            if (send == null) return false;
            Class<?> lz3 = Reflect.loadClass("lz3", loader);
            Class<?> kod = Reflect.loadClass("kod", loader);
            ReflectMethod scopeOf = Reflect.findMethodMatching(lz3, "W",
                    (Predicate<ReflectMethod>) method -> method.isStatic() && method.getParameterCount() == 1);
            ReflectMethod launch = Reflect.findMethodMatching(kod, "L",
                    (Predicate<ReflectMethod>) method -> method.isStatic() && method.getParameterCount() == 5
                            && method.getParameterTypes()[3] == Function2.class);
            if (scopeOf == null || launch == null) return false;
            Object scope = scopeOf.invoke(null, vm);
            if (scope == null) return false;
            Function2<Object, Object, Object> block = new Function2<Object, Object, Object>() {
                @Override
                public Object invoke(Object coroutineScope, Object continuation) {
                    try {
                        return send.invoke(vm, request, true, 0, continuation);
                    } catch (Throwable t) {
                        LocketLogger.w(TAG, "Direct delete for both sides failed", t);
                        return null;
                    }
                }
            };
            launch.invoke(null, scope, null, null, block, 3);
            return true;
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Could not start direct delete for both sides", error);
            return false;
        }
    }

    /** Resolves {@code Lcf4.DELETE} from the chat's direct command enum. */
    static Object findDeleteType(ClassLoader loader) {
        try {
            Class<?> actionType = Reflect.findClass("cf4", loader);
            if (actionType == null) return null;
            ReflectMethod values = Reflect.findMethod(actionType, "values");
            if (values != null) {
                Object result = values.invoke(null);
                if (result instanceof Object[]) {
                    for (Object constant : (Object[]) result) {
                        if (constant instanceof Enum<?> && "DELETE".equals(((Enum<?>) constant).name())) {
                            return constant;
                        }
                    }
                }
            }
            ReflectMethod valueOf = Reflect.findMethod(actionType, "valueOf", String.class);
            return valueOf != null ? valueOf.invoke(null, "DELETE") : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static final class DirectDeleteClick implements Function0<Object> {
        private final WeakReference<Object> vmRef;
        private final String conversationId;
        private final String messageId;
        private final boolean own;
        private final Object unsendClick;

        DirectDeleteClick(WeakReference<Object> vmRef, String conversationId, String messageId,
                boolean own, Object unsendClick) {
            this.vmRef = vmRef;
            this.conversationId = conversationId;
            this.messageId = messageId;
            this.own = own;
            this.unsendClick = unsendClick;
        }

        @Override
        public Object invoke() {
            try {
                Object vm = vmRef.get();
                if (vm == null) vm = activeDirectVm.get();
                Object targetVm = vm;
                Runnable deleteForMe = () -> hideAndRefreshDirect(targetVm, conversationId, messageId);
                Runnable deleteForBoth = own ? () -> {
                    try {
                        if (deleteDirectForBoth(targetVm, messageId)) return;
                        if (unsendClick instanceof Function0<?>) {
                            ((Function0<?>) unsendClick).invoke();
                        }
                    } catch (Throwable error) {
                        LocketLogger.w(TAG, "Direct delete for both sides failed", error);
                    }
                } : null;
                showDeleteChoice(deleteForMe, deleteForBoth);
            } catch (Throwable error) {
                LocketLogger.w(TAG, "Direct delete click failed", error);
            }
            return resolveKotlinUnit();
        }
    }

    private static final class GroupDeleteClick implements Function0<Object> {
        private final WeakReference<Object> vmRef;
        private final String groupId;
        private final String messageId;
        private final Object deleteCallback;

        GroupDeleteClick(WeakReference<Object> vmRef, String groupId, String messageId,
                Object deleteCallback) {
            this.vmRef = vmRef;
            this.groupId = groupId;
            this.messageId = messageId;
            this.deleteCallback = deleteCallback;
        }

        @Override
        @SuppressWarnings("unchecked")
        public Object invoke() {
            try {
                Object vm = vmRef.get();
                if (vm == null) vm = activeGroupVm.get();
                Object targetVm = vm;
                Runnable deleteForMe = () -> hideAndRefreshGroup(targetVm, groupId, messageId);
                Runnable deleteForBoth = deleteCallback instanceof Function2 ? () -> {
                    try {
                        Object deleteAction = LocketGroupUnsend.findDeleteAction(
                                deleteCallback.getClass().getClassLoader());
                        if (deleteAction != null) {
                            ((Function2<Object, Object, Object>) deleteCallback)
                                    .invoke(messageId, deleteAction);
                        }
                    } catch (Throwable error) {
                        LocketLogger.w(TAG, "Group delete for both sides failed", error);
                    }
                } : null;
                showDeleteChoice(deleteForMe, deleteForBoth);
            } catch (Throwable error) {
                LocketLogger.w(TAG, "Group delete click failed", error);
            }
            return resolveKotlinUnit();
        }
    }
}
