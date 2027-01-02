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
// Moves one of Locket's own Compose elements to a given place on screen.

package me.toidicakhia.extension.locket.ui;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.concurrent.ConcurrentHashMap;
import kotlin.jvm.functions.Function1;
import me.toidicakhia.extension.locket.debug.LocketLogger;
import me.toidicakhia.extension.shared.reflect.Reflect;
import me.toidicakhia.extension.shared.reflect.ReflectMethod;
import me.toidicakhia.extension.shared.reflect.ReflectProxy;

/**
 * A {@code Modifier.layout} whose target is asked for on every measure pass, so it can stay attached
 * in every orientation: without a target the element is laid out exactly as Locket wants it. The
 * element itself is untouched, so its content, badges and clicks keep working where it ends up.
 *
 * <p>Names verified against Locket 2.6.2: {@code Lko9;->F} is {@code Modifier.layout}, {@code Lht9;}
 * the measure scope, {@code Lzs9;} a measurable, {@code Lfkb;} a placeable, {@code Lekb;} the
 * placement scope and {@code Leu8;} layout coordinates.
 */
public final class LocketComposePin {

    /** What a target's position is measured from. */
    enum Origin {
        WINDOW,
        /** The page the element is on, so it swipes along. */
        PAGE,
        /** The element's stock place, for a page itself. */
        SELF
    }

    /** Where an element goes, in pixels. */
    static final class Target {
        final int left;
        final int top;
        final int width;
        final int height;
        /** Stretches the element to the target; otherwise it keeps its size and is centered. */
        final boolean fill;
        final Origin origin;

        final int windowWidth;
        final int windowHeight;
        final int measureWidth;
        final int measureHeight;

        Target(float[] bounds, boolean fill, Origin origin, int windowWidth, int windowHeight) {
            this(bounds, fill, origin, windowWidth, windowHeight, 0, 0);
        }

        Target(float[] bounds, boolean fill, Origin origin, int windowWidth, int windowHeight,
                int measureWidth, int measureHeight) {
            left = Math.round(bounds[0]);
            top = Math.round(bounds[1]);
            width = Math.max(0, Math.round(bounds[2]) - left);
            height = Math.max(0, Math.round(bounds[3]) - top);
            this.fill = fill;
            this.origin = origin;
            this.windowWidth = windowWidth;
            this.windowHeight = windowHeight;
            this.measureWidth = Math.max(0, measureWidth);
            this.measureHeight = Math.max(0, measureHeight);
        }
    }

    interface TargetSource {
        /** Target for the current window, or {@code null} to leave the element where it is. */
        Target targetFor(String key);
    }

    private static final String TAG = "LocketComposePin";

    private static final class Handles {
        final Class<?> measurePolicy = Reflect.loadClass("bn6");
        final ReflectMethod layoutModifier;
        final ReflectMethod layout;
        final ReflectMethod measure;
        final ReflectMethod constraintsOf;
        final ReflectMethod minWidth;
        final ReflectMethod minHeight;
        final ReflectMethod maxWidth;
        final ReflectMethod maxHeight;
        final ReflectMethod coordinates;
        final ReflectMethod toRoot;
        final ReflectMethod positionOf;
        final ReflectMethod parent;
        final ReflectMethod attached;
        final ReflectMethod size;
        final ReflectMethod then;
        final ReflectMethod place;
        final ReflectMethod placeScaled;
        final ReflectMethod scaleX;
        final ReflectMethod scaleY;

        Handles() {
            Class<?> modifier = Reflect.loadClass("a5a");
            Class<?> constraints = Reflect.loadClass("ri3");
            Class<?> placeable = Reflect.loadClass("fkb");
            Class<?> placement = Reflect.loadClass("ekb");
            Class<?> layer = Reflect.loadClass("k4d");
            layoutModifier = Reflect.method(Reflect.loadClass("ko9"), "F", modifier, measurePolicy);
            layout = Reflect.method(Reflect.loadClass("ht9"), "K0", int.class, int.class, java.util.Map.class, Function1.class);
            measure = Reflect.method(Reflect.loadClass("zs9"), "y", long.class);
            constraintsOf = Reflect.method(Reflect.loadClass("si3"), "h", int.class, int.class, int.class, int.class);
            minWidth = Reflect.method(constraints, "j", long.class);
            maxWidth = Reflect.method(constraints, "h", long.class);
            minHeight = Reflect.method(constraints, "i", long.class);
            maxHeight = Reflect.method(constraints, "g", long.class);
            coordinates = Reflect.method(placement, "b");
            Class<?> coordinatesType = Reflect.loadClass("eu8");
            toRoot = Reflect.method(coordinatesType, "T", long.class);
            positionOf = Reflect.method(coordinatesType, "M", coordinatesType, long.class);
            parent = Reflect.method(coordinatesType, "I");
            attached = Reflect.method(coordinatesType, "t");
            size = Reflect.method(coordinatesType, "o");
            then = Reflect.method(modifier, "H", modifier);
            place = Reflect.method(placement, "g", placeable, int.class, int.class, float.class);
            placeScaled = Reflect.method(placement, "r", placement, placeable, int.class, int.class, Function1.class, int.class);
            scaleX = Reflect.method(layer, "r", float.class);
            scaleY = Reflect.method(layer, "s", float.class);
        }
    }

    private static final int MAX_SCALE_CACHE = 64;
    private static final ConcurrentHashMap<String, Object> POLICIES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, WeakReference<Object>> TRACKED = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Function1<Object, Object>> SCALE_BLOCKS = new ConcurrentHashMap<>();
    private static volatile Handles handles;
    private static volatile boolean unavailable;

    private LocketComposePin() {}

    /** {@code modifier} with the whole element pinned to whatever {@code source} returns for {@code key}. */
    static Object pin(Object modifier, String key, TargetSource source) {
        return wrap(modifier, key, (h, scope, measurable, constraints) -> measure(h, scope, measurable, constraints, key, source));
    }

    /** Keeps an eye on an element without moving it, for {@link #isShown}. */
    public static Object track(Object modifier, String key) {
        return wrap(modifier, "track:" + key, (h, scope, measurable, constraints) -> {
            Object child = h.measure.invoke(measurable, constraints);
            return h.layout.invoke(scope, width(child), height(child), Collections.emptyMap(),
                    (Function1<Object, Object>) placement -> {
                        Object coordinates = h.coordinates.invoke(placement);
                        if (coordinates != null) {
                            TRACKED.put(key, new WeakReference<>(coordinates));
                        }
                        h.place.invoke(placement, child, 0, 0, 0f);
                        return LocketComposeBridge.resolveKotlinUnit();
                    });
        });
    }

    /** Whether {@code key} has been measured via {@link #pin} or {@link #track}. */
    public static boolean isTracked(String key) {
        return key != null && TRACKED.containsKey(key);
    }

    /** Whether a {@link #track tracked} or {@link #pin pinned} element is on screen right now. */
    public static boolean isShown(String key) {
        if (key == null) {
            return false;
        }
        try {
            WeakReference<Object> reference = TRACKED.get(key);
            Object coordinates = reference != null ? reference.get() : null;
            Handles h = handles;
            return coordinates != null && h != null && Boolean.TRUE.equals(h.attached.invoke(coordinates));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private interface Policy {
        Object measure(Handles h, Object scope, Object measurable, long constraints);
    }

    private static Handles resolveHandles() {
        Handles h = handles;
        if (h != null || unavailable) {
            return h;
        }
        try {
            h = new Handles();
            handles = h;
            return h;
        } catch (Throwable error) {
            unavailable = true;
            LocketLogger.w(TAG, "Landscape layout unavailable", error);
            return null;
        }
    }

    private static Object wrap(Object modifier, String key, Policy policy) {
        Object companion = LocketComposeBridge.modifierCompanion();
        if (modifier == null || companion == null) {
            return modifier;
        }
        Handles h = resolveHandles();
        if (h == null) {
            return modifier;
        }
        try {
            Object measurePolicy = POLICIES.get(key);
            if (measurePolicy == null) {
                // One policy per key: a new one on every recomposition would force a new layout pass.
                Handles resolved = h;
                measurePolicy = ReflectProxy.newProxy(h.measurePolicy.getClassLoader(), h.measurePolicy, (proxy, method, args) -> {
                    if (args == null || args.length != 3) {
                        return objectMethod(proxy, method.getName(), args);
                    }
                    return policy.measure(resolved, args[0], args[1], Reflect.<Long>readField(args[2], "a"));
                });
                Object earlier = POLICIES.putIfAbsent(key, measurePolicy);
                measurePolicy = earlier != null ? earlier : measurePolicy;
            }
            // First in the chain, so size, background and clicks all move along.
            return h.then.invoke(h.layoutModifier.invokeStatic(companion, measurePolicy), modifier);
        } catch (Throwable error) {
            LocketLogger.w(TAG, "Failed to apply layout modifier for " + key, error);
            return modifier;
        }
    }

    private static Function1<Object, Object> scaleBlock(Handles h, float scale) {
        int bits = Float.floatToIntBits(scale);
        Function1<Object, Object> cached = SCALE_BLOCKS.get(bits);
        if (cached != null) {
            return cached;
        }
        Function1<Object, Object> block = layer -> {
            h.scaleX.invoke(layer, scale);
            h.scaleY.invoke(layer, scale);
            return LocketComposeBridge.resolveKotlinUnit();
        };
        if (SCALE_BLOCKS.size() >= MAX_SCALE_CACHE) {
            SCALE_BLOCKS.clear();
        }
        Function1<Object, Object> earlier = SCALE_BLOCKS.putIfAbsent(bits, block);
        return earlier != null ? earlier : block;
    }

    private static Object objectMethod(Object proxy, String name, Object[] args) {
        switch (name) {
            case "hashCode":
                return System.identityHashCode(proxy);
            case "equals":
                return args != null && args.length == 1 && proxy == args[0];
            default:
                return TAG;
        }
    }

    private static Object measure(Handles h, Object scope, Object measurable, long constraints, String key,
            TargetSource source) {
        // Read here so a rotation measures again even when Locket's own constraints did not change.
        LocketComposeBridge.observeWindow();
        Target target = source.targetFor(key);
        if (target == null) {
            return unchanged(h, scope, measurable, constraints, key);
        }
        // Room to keep its own size on narrow phones, where it is then scaled down to fit.
        int minW = target.measureWidth > 0 ? target.measureWidth : (target.fill ? target.width : 0);
        int maxW = target.measureWidth > 0 ? target.measureWidth : (target.fill ? target.width : target.width * 2);
        int minH = target.measureHeight > 0 ? target.measureHeight : (target.fill ? target.height : 0);
        int maxH = target.measureHeight > 0 ? target.measureHeight : (target.fill ? target.height : target.height * 2);
        long wanted = h.constraintsOf.<Long>invokeStatic(minW, maxW, minH, maxH);
        Object child = h.measure.invoke(measurable, wanted);
        int childWidth = width(child);
        int childHeight = height(child);
        // A page keeps its stock room, so swiping works as before. The place anything else leaves
        // behind collapses to the least its parent accepts.
        boolean page = target.origin == Origin.SELF;
        int room = page ? target.windowWidth : h.minWidth.invokeStatic(constraints);
        int roomHeight = page ? target.windowHeight : h.minHeight.invokeStatic(constraints);
        float scale = Math.min(1f, Math.min(target.width / (float) Math.max(1, childWidth),
                target.height / (float) Math.max(1, childHeight)));
        return h.layout.invoke(scope, room, roomHeight, Collections.emptyMap(),
                (Function1<Object, Object>) placement -> {
                    Object coordinates = h.coordinates.invoke(placement);
                    if (coordinates != null) {
                        TRACKED.put(key, new WeakReference<>(coordinates));
                    }
                    long origin = origin(h, coordinates, target);
                    int x = target.left + (target.width - childWidth) / 2 - Math.round(Float.intBitsToFloat((int) (origin >> 32)));
                    int y = target.top + (target.height - childHeight) / 2 - Math.round(Float.intBitsToFloat((int) origin));
                    if (scale >= 1f) {
                        h.place.invoke(placement, child, x, y, 0f);
                    } else {
                        h.placeScaled.invokeStatic(placement, child, x, y, scaleBlock(h, scale), 0);
                    }
                    return LocketComposeBridge.resolveKotlinUnit();
                });
    }

    private static Object unchanged(Handles h, Object scope, Object measurable, long constraints, String key) {
        Object child = h.measure.invoke(measurable, constraints);
        return h.layout.invoke(scope, width(child), height(child), Collections.emptyMap(),
                (Function1<Object, Object>) placement -> {
                    Object coordinates = h.coordinates.invoke(placement);
                    if (coordinates != null) {
                        TRACKED.put(key, new WeakReference<>(coordinates));
                    }
                    h.place.invoke(placement, child, 0, 0, 0f);
                    return LocketComposeBridge.resolveKotlinUnit();
                });
    }

    /** Packed position of the element's stock place on its page, or in the window. */
    private static long origin(Handles h, Object coordinates, Target target) {
        if (coordinates == null || target.origin == Origin.SELF) {
            return 0L;
        }
        if (!Boolean.TRUE.equals(h.attached.invoke(coordinates))) {
            return 0L;
        }
        if (target.origin == Origin.PAGE) {
            // Pages fill the window, so the first ancestor as large as it is the page.
            Object page = h.parent.invoke(coordinates);
            while (page != null) {
                long size = h.size.invoke(page);
                if ((int) (size >> 32) >= target.windowWidth - 2 && (int) size >= target.windowHeight - 2) {
                    return h.positionOf.<Long>invoke(page, coordinates, 0L);
                }
                page = h.parent.invoke(page);
            }
        }
        return h.toRoot.<Long>invoke(coordinates, 0L);
    }

    private static int width(Object placeable) {
        return Reflect.<Integer>readField(placeable, "a");
    }

    private static int height(Object placeable) {
        return Reflect.<Integer>readField(placeable, "b");
    }
}
