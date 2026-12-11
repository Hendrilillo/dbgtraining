package com.hendrilillo.dbgtraining.training;

import com.hendrilillo.dbgtraining.physique.PhysiqueStat;

/**
 * The five base exercises. Each one is a practice channel of Dragon Block Galactic's own
 * Growth (the base mod has one power value, not separate stats) and feeds one physique
 * stat of this addon, which is what makes the exercises different from each other.
 */
public enum Exercise {
    // rate = growth per second of perfect training, relative to Dragon Block Galactic's own
    // ki-charge practice (1.0 = exactly what charging ki pays at the same spot).
    // secondsPerRep = how long one rep of the minigame really takes, so each rep pays for
    // the time it represents and every exercise lands on its rate.
    //               config key        minigame              physique stat             minRepTicks rate  s/rep stamina fatigue
    PUSH_UPS        ("pushUps",        Minigame.RHYTHM,      PhysiqueStat.MUSCLE,       12,  1.00, 0.70, 0.020, 0.45),
    DUMBBELLS       ("dumbbells",      Minigame.HOLD_RELEASE,PhysiqueStat.MUSCLE,       16,  1.15, 1.30, 0.025, 0.55),
    KI_CONDITIONING ("kiConditioning", Minigame.CHARGE,      PhysiqueStat.CONDITIONING, 30,  1.30, 2.00, 0.010, 1.20),
    PLANK           ("plank",          Minigame.BALANCE,     PhysiqueStat.ENDURANCE,    18,  1.10, 1.00, 0.012, 0.30),
    PULL_UPS        ("pullUps",        Minigame.CADENCE,     PhysiqueStat.CARDIO,       10,  1.00, 0.90, 0.022, 0.45);

    public enum Minigame { RHYTHM, HOLD_RELEASE, CHARGE, BALANCE, CADENCE }

    private final String configKey;
    public final Minigame minigame;
    public final PhysiqueStat stat;
    /** Server-side floor between two reps; anything faster is ignored. */
    public final int minRepTicks;
    public final double defaultRate;
    public final double secondsPerRep;
    public final double defaultStaminaCost;
    public final double defaultFatigue;

    Exercise(String configKey, Minigame minigame, PhysiqueStat stat, int minRepTicks,
             double defaultRate, double secondsPerRep, double defaultStaminaCost, double defaultFatigue) {
        this.configKey = configKey;
        this.minigame = minigame;
        this.stat = stat;
        this.minRepTicks = minRepTicks;
        this.defaultRate = defaultRate;
        this.secondsPerRep = secondsPerRep;
        this.defaultStaminaCost = defaultStaminaCost;
        this.defaultFatigue = defaultFatigue;
    }

    public String configKey() {
        return configKey;
    }

    public String translationKey() {
        return "exercise.dbgtraining." + configKey;
    }

    public static Exercise byId(int id) {
        Exercise[] all = values();
        return id >= 0 && id < all.length ? all[id] : null;
    }
}
