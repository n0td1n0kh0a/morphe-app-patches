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
package me.toidicakhia.extension.t2s;

import android.content.Context;
import android.content.res.Resources;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import me.toidicakhia.extension.shared.reflect.Reflect;
import me.toidicakhia.extension.shared.reflect.ReflectField;
import me.toidicakhia.extension.shared.reflect.ReflectMethod;
import me.toidicakhia.extension.shared.reflect.ReflectProxy;

/**
 * Runtime support for the T2S compact pre-made rules section.
 *
 * <p>The Speaking text process screen collapses the three built-in pre-made
 * rules into a dropdown card. The header row shows the localized "Pre-made
 * rules" title with the number of active rules and a chevron; tapping it
 * expands the rules as one card with a label and a compact switch per rule,
 * identical in portrait and landscape. The patch draws the layouts with
 * synthetic Compose composables on {@code Ll/ta} and calls back here for the
 * localized labels, the observed rule states and the display list filtered by
 * the search query.</p>
 */
public final class T2sCompactRules {

    private static final int PREMADE_TITLE_RES = 0x7f1102ea; // tts_settings_text_process_pre_made

    private static final Object PROXY_LOCK = new Object();
    private static final Map<Class<?>, ReflectMethod> RULE_LIVE_DATA = new ConcurrentHashMap<>();
    private static final Map<Class<?>, ReflectMethod> RULE_TITLE = new ConcurrentHashMap<>();

    private static volatile Context appContext;
    private static volatile List<?> premadeFull = Collections.emptyList();
    private static volatile List<?> premadeDisplay = Collections.emptyList();
    private static volatile Object bodyContent;
    private static final Object[] switchToggles = new Object[3];
    private static volatile ReflectMethod bodyContentMethod;
    private static volatile ReflectMethod headerContentMethod;
    private static volatile Object unit;
    private static volatile Boolean numberingEnabled;

    private T2sCompactRules() {
    }

    public static void onContext(Context context) {
        if (context != null) {
            appContext = context.getApplicationContext();
        }
        numberingEnabled = null;
    }

    /**
     * Recomputes the visible pre-made rules from the full list and the current
     * search query. Called on every composition of the compact section so the
     * rows follow the search filter without blocking the scroll path.
     */
    public static void prepare(List<?> full, String query) {
        List<?> safeFull = full == null ? Collections.emptyList() : full;
        premadeFull = safeFull;
        List<?> display = T2sRuleSearch.filterPremade(safeFull, query);
        premadeDisplay = display == null ? Collections.emptyList() : display;
    }

    public static int count() {
        return premadeDisplay.size();
    }

    /** Total number of pre-made rules, ignoring the search filter. */
    public static int fullCount() {
        return premadeFull.size();
    }

    /** LiveData state of the rule at {@code slot} in the full (unfiltered) list. */
    public static Object fullSlotState(int slot) {
        List<?> full = premadeFull;
        if (slot < 0 || slot >= full.size()) {
            return null;
        }
        return stateOf(full.get(slot));
    }

    /** Returns the rule visible at {@code slot}, or {@code null} when hidden. */
    public static Object ruleAt(int slot) {
        List<?> display = premadeDisplay;
        if (slot < 0 || slot >= display.size()) {
            return null;
        }
        return display.get(slot);
    }

    /** Returns the rule's LiveData state object for the given display slot. */
    public static Object slotState(int slot) {
        Object rule = ruleAt(slot);
        if (rule == null) {
            return null;
        }
        return stateOf(rule);
    }

    private static Object stateOf(Object rule) {
        try {
            Class<?> type = rule.getClass();
            ReflectMethod method = RULE_LIVE_DATA.get(type);
            if (method == null) {
                method = Reflect.findMethodByCount(type, "a", 0);
                if (method != null) {
                    RULE_LIVE_DATA.put(type, method);
                }
            }
            return method == null ? null : method.invoke(rule);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Returns the rule object at {@code slot}; used to build its toggle lambda. */
    public static Object slotRule(int slot) {
        return ruleAt(slot);
    }

    /**
     * Localized short label for a pre-made rule slot. Number rules patch adds
     * the 1-based position prefix only when that patch is active, matching the
     * numbering used by the rest of the rule list.
     */
    public static String slotLabel(int slot) {
        Object rule = ruleAt(slot);
        if (rule == null) {
            return "";
        }
        String label = shortLabel(rule);
        int number = numberingEnabled()
                ? T2sRuleNumbers.premadeIndex(premadeFull, rule)
                : 0;
        return T2sRuleNumbers.prefixed(number, label);
    }

    /**
     * Localized dropdown header title, for example "Pre-made rules (3 rules
     * active)". Uses the app's own "Pre-made rules" string when available.
     */
    public static String dropdownTitle(int active) {
        Context context = appContext;
        String base = null;
        if (context != null) {
            try {
                base = context.getString(PREMADE_TITLE_RES);
            } catch (Throwable ignored) {
            }
        }
        if (base == null || base.trim().isEmpty()) {
            base = "Pre-made rules";
        }
        return dropdownTitleFor(currentLanguage(), base, active);
    }

    static String dropdownTitleFor(String language, String base, int active) {
        String key = language == null ? "en" : language.toLowerCase(Locale.ROOT);
        int count = Math.max(0, active);
        if ("vi".equals(key)) {
            return base + " (" + count + " quy tắc đang bật)";
        }
        if ("zh".equals(key)) {
            return base + " (" + count + " 条规则已启用)";
        }
        return base + " (" + count + (count == 1 ? " rule active" : " rules active") + ")";
    }

    /** Composable content lambda for the dropdown header card. */
    public static Object newHeaderContent(Object state) {
        if (state == null) {
            return null;
        }
        return newComposerProxy((proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                return objectMethod(proxy, method, args);
            }
            if ("i0".equals(method.getName()) && args != null && args.length == 2) {
                renderHeaderContent(state, args[0]);
                return unit();
            }
            return null;
        });
    }

    /** Click lambda that flips the remembered expanded state of the dropdown. */
    public static Object newExpandToggle(Object state) {
        if (state == null) {
            return null;
        }
        try {
            Class<?> lambdaClass = Reflect.loadClass("l.o52");
            return ReflectProxy.newProxy(
                    lambdaClass.getClassLoader(),
                    lambdaClass,
                    (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) {
                            return objectMethod(proxy, method, args);
                        }
                        if ("d".equals(method.getName())) {
                            toggleState(state);
                            return unit();
                        }
                        return null;
                    });
        } catch (Throwable t) {
            return null;
        }
    }

    private static void toggleState(Object state) {
        try {
            ReflectMethod getValue = Reflect.findMethodByCount(state.getClass(), "getValue", 0);
            ReflectMethod setValue = Reflect.findMethodByCount(state.getClass(), "setValue", 1);
            if (getValue == null || setValue == null) {
                return;
            }
            Object current = getValue.invoke(state);
            boolean expanded = current instanceof Boolean && (Boolean) current;
            setValue.invoke(state, Boolean.valueOf(!expanded));
        } catch (Throwable ignored) {
        }
    }

    private static void renderHeaderContent(Object state, Object composer) {
        if (composer == null) {
            return;
        }
        try {
            Class<?> helper = Reflect.loadClass("l.ta");
            ReflectMethod method = headerContentMethod;
            if (method == null) {
                method = Reflect.findMethodByCount(helper, "t2sDropdownHeaderContent", 2);
                headerContentMethod = method;
            }
            if (method != null) {
                method.invokeStatic(state, composer);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Composable content lambda for the dropdown body card. */
    public static Object newBodyContent() {
        Object cached = bodyContent;
        if (cached != null) {
            return cached;
        }
        synchronized (PROXY_LOCK) {
            if (bodyContent == null) {
                bodyContent = newComposerProxy((proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return objectMethod(proxy, method, args);
                    }
                    if ("i0".equals(method.getName()) && args != null && args.length == 2) {
                        renderBodyContent(args[0]);
                        return unit();
                    }
                    return null;
                });
            }
            return bodyContent;
        }
    }

    /** Switch callback (Function1<Boolean, Unit>) for one rule's mini switch. */
    public static Object newSwitchToggle(int slot) {
        final int index = Math.max(0, Math.min(slot, 2));
        Object cached = switchToggles[index];
        if (cached != null) {
            return cached;
        }
        synchronized (PROXY_LOCK) {
            cached = switchToggles[index];
            if (cached == null) {
                try {
                    Class<?> lambdaClass = Reflect.loadClass("l.q52");
                    cached = ReflectProxy.newProxy(
                            lambdaClass.getClassLoader(),
                            lambdaClass,
                            (proxy, method, args) -> {
                                if (method.getDeclaringClass() == Object.class) {
                                    return objectMethod(proxy, method, args);
                                }
                                if ("M".equals(method.getName()) && args != null && args.length == 1) {
                                    toggleSlot(index);
                                    return unit();
                                }
                                return null;
                            });
                } catch (Throwable t) {
                    cached = null;
                }
                switchToggles[index] = cached;
            }
            return cached;
        }
    }

    private static void toggleSlot(int slot) {
        Object rule = ruleAt(slot);
        if (rule == null) {
            return;
        }
        Object liveData = slotState(slot);
        if (liveData == null) {
            return;
        }
        try {
            ReflectMethod getValue = Reflect.findMethodByCount(liveData.getClass(), "getValue", 0);
            ReflectMethod setValue = Reflect.findMethod(liveData.getClass(), "q", Object.class);
            if (getValue == null || setValue == null) {
                return;
            }
            Object current = getValue.invoke(liveData);
            boolean checked = current instanceof Boolean && (Boolean) current;
            setValue.invoke(liveData, Boolean.valueOf(!checked));
        } catch (Throwable ignored) {
        }
    }

    /**
     * Bridges a Java proxy content lambda back into the synthetic composable
     * on {@code Ll/ta}: renders {@code t2sPremadeBodyContent(Composer)}.
     */
    private static void renderBodyContent(Object composer) {
        if (composer == null) {
            return;
        }
        try {
            Class<?> helper = Reflect.loadClass("l.ta");
            ReflectMethod method = bodyContentMethod;
            if (method == null) {
                method = Reflect.findMethodByCount(helper, "t2sPremadeBodyContent", 1);
                bodyContentMethod = method;
            }
            if (method != null) {
                method.invokeStatic(composer);
            }
        } catch (Throwable ignored) {
        }
    }

    private static Object newComposerProxy(ReflectProxy.Handler handler) {
        try {
            Class<?> lambdaClass = Reflect.loadClass("l.e62");
            return ReflectProxy.newProxy(lambdaClass.getClassLoader(), lambdaClass, handler);
        } catch (Throwable t) {
            throw new RuntimeException("T2S compact rules: cannot create content lambda", t);
        }
    }

    private static String shortLabel(Object rule) {
        String className = rule.getClass().getName();
        String language = currentLanguage();
        if (className.endsWith(".ek4")) {
            String webLinks = webLinksLabel(language);
            if (webLinks != null) {
                return webLinks;
            }
        }
        return shortLabelFor(className, language);
    }

    static String shortLabelFor(String className, String language) {
        String key = language == null ? "en" : language.toLowerCase(Locale.ROOT);
        if (className != null && className.endsWith(".ek4")) {
            if ("vi".equals(key)) {
                return "Liên kết web";
            }
            if ("zh".equals(key)) {
                return "网页链接";
            }
            return "Web links";
        }
        if (className != null && className.endsWith(".dk4")) {
            if ("vi".equals(key)) {
                return "Dấu câu";
            }
            if ("zh".equals(key)) {
                return "标点";
            }
            return "Punctuation";
        }
        if (className != null && className.endsWith(".fk4")) {
            return "Wikipedia";
        }
        return null;
    }

    private static String webLinksLabel(String language) {
        try {
            Class<?> ruleClass = Reflect.loadClass("l.ek4");
            ReflectField field = Reflect.findField(ruleClass, "H");
            if (field == null) {
                return null;
            }
            Object map = field.getStatic();
            if (map instanceof Map<?, ?>) {
                Object value = ((Map<?, ?>) map).get(language);
                if (value instanceof String) {
                    return (String) value;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String currentLanguage() {
        Context context = appContext;
        if (context != null) {
            try {
                return context.getResources().getConfiguration().locale.getLanguage();
            } catch (Throwable ignored) {
            }
        }
        return Locale.getDefault().getLanguage();
    }

    private static boolean numberingEnabled() {
        Boolean enabled = numberingEnabled;
        if (enabled != null) {
            return enabled;
        }
        synchronized (T2sCompactRules.class) {
            enabled = numberingEnabled;
            if (enabled == null) {
                try {
                    Class<?> rowLambda = Reflect.loadClass("l.ow5");
                    enabled = Reflect.findField(rowLambda, "t2sPremade") != null;
                } catch (Throwable ignored) {
                    enabled = Boolean.FALSE;
                }
                numberingEnabled = enabled;
            }
            return enabled;
        }
    }

    private static Object unit() {
        Object value = unit;
        if (value != null) {
            return value;
        }
        try {
            Class<?> unitClass = Reflect.loadClass("l.he6");
            ReflectField field = Reflect.findField(unitClass, "a");
            unit = field != null ? field.getStatic() : null;
        } catch (Throwable ignored) {
            unit = new Object();
        }
        return unit;
    }

    private static Object objectMethod(Object proxy, ReflectMethod method, Object[] args) {
        String name = method.getName();
        if ("hashCode".equals(name)) {
            return System.identityHashCode(proxy);
        }
        if ("equals".equals(name)) {
            return args != null && args.length == 1 && proxy == args[0];
        }
        if ("toString".equals(name)) {
            return "T2sCompactRulesContent";
        }
        return null;
    }
}
