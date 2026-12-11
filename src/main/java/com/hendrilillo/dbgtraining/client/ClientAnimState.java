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
        return ENTRIES.get(player);
    }

    public static void clear() {
        ENTRIES.clear();
    }
}
