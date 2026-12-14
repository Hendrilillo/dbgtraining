package com.hendrilillo.dbgtraining.client;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Which visible players are training, and when their last rep happened (client clock, ms). */
public final class ClientAnimState {

    public static final class Entry {
        public final int exercise;
        public final float strain;
        public long lastEventMs;
        public int lastEvent;
        public final long startMs;

        Entry(int exercise, float strain, long now) {
            this.exercise = exercise;
            this.strain = strain;
            this.startMs = now;
            this.lastEventMs = Long.MIN_VALUE / 2;
        }
    }

    private static final Map<UUID, Entry> ENTRIES = new HashMap<>();

    /** Exercise previewed in the training menu for the local player, or -1. Client-only, never sent. */
    private static int previewExercise = -1;
    private static UUID previewPlayer;
    private static Entry previewEntry;

    private ClientAnimState() { }

    public static void update(UUID player, int exercise, int event, float strain) {
        long now = System.currentTimeMillis();
        if (exercise < 0) {
            ENTRIES.remove(player);
            return;
        }
        Entry e = ENTRIES.get(player);
        if (e == null || e.exercise != exercise) {
            e = new Entry(exercise, strain, now);
            ENTRIES.put(player, e);
        }
        if (event != 0) {
            e.lastEvent = event;
            e.lastEventMs = now;
        }
    }

    public static Entry get(UUID player) {
        Entry real = ENTRIES.get(player);
        if (real != null || previewExercise < 0 || !player.equals(previewPlayer)) {
            return real;
        }
        return previewEntry;
    }

    /**
     * Shows an exercise on the local player while the training menu hovers it (-1 to stop). Reps are
     * faked on a loop so the preview moves the way the exercise does.
     */
    public static void preview(UUID player, int exercise) {
        if (exercise < 0 || player == null) {
            previewExercise = -1;
            previewEntry = null;
            return;
        }
        long now = System.currentTimeMillis();
        if (exercise != previewExercise || !player.equals(previewPlayer) || previewEntry == null) {
            previewExercise = exercise;
            previewPlayer = player;
            previewEntry = new Entry(exercise, 0.15f, now);
        }
        // One rep every 1.4 s; ki self-conditioning releases every 3 s, after a run of chest blows.
        long period = exercise == com.hendrilillo.dbgtraining.training.Exercise.KI_CONDITIONING.ordinal() ? 3000L : 1400L;
        long into = (now - previewEntry.startMs) % period;
        previewEntry.lastEvent = 1;
        previewEntry.lastEventMs = now - into;
    }

    public static void clear() {
        ENTRIES.clear();
        previewExercise = -1;
        previewEntry = null;
    }
}
