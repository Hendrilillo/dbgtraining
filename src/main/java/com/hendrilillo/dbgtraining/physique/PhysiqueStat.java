package com.hendrilillo.dbgtraining.physique;

/** The physique values this addon tracks, each 0-1000. */
public enum PhysiqueStat {
    MUSCLE, FAT, ENDURANCE, CARDIO, CONDITIONING;

    public static final double MAX = 1000.0;

    public String translationKey() {
        return "physique.dbgtraining." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
