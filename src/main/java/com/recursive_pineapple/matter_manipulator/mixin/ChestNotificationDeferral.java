package com.recursive_pineapple.matter_manipulator.mixin;

import com.gtnewhorizon.gtnhlib.util.CoordinatePacker;

import it.unimi.dsi.fastutil.longs.LongList;

/**
 * Controls whether {@code BlockChest.func_149954_e} defers neighbor notifications (flag 1)
 * while {@code FSMMove.InterceptedWorld} is placing blocks, and records the coordinates whose
 * notifications were suppressed so {@code FSMMove} can replay them through {@code InterceptedWorld}.
 */
public class ChestNotificationDeferral {

    private static final ThreadLocal<LongList> DEFERRED_COORDS = new ThreadLocal<>();

    private ChestNotificationDeferral() {}

    public static boolean shouldDefer() {
        return DEFERRED_COORDS.get() != null;
    }

    public static LongList pushDefer(LongList sink) {
        LongList prev = DEFERRED_COORDS.get();
        DEFERRED_COORDS.set(sink);
        return prev;
    }

    public static void restoreDefer(LongList prev) {
        if (prev != null) {
            DEFERRED_COORDS.set(prev);
        } else {
            DEFERRED_COORDS.remove();
        }
    }

    public static void recordDeferred(int x, int y, int z) {
        LongList sink = DEFERRED_COORDS.get();
        if (sink != null) {
            sink.add(CoordinatePacker.pack(x, y, z));
        }
    }
}
