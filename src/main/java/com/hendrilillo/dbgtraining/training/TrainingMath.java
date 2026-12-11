package com.hendrilillo.dbgtraining.training;

/**
 * Pure formulas, kept free of game classes so they are easy to reason about and test.
 */
public final class TrainingMath {

    private TrainingMath() { }

    /** Rep result codes sent by the client. */
    public static final int MISS = 0;
    public static final int GOOD = 1;
    public static final int PERFECT = 2;

    /**
     * Size of the minigame's success zone relative to normal (1.0). Heavier gravity and
     * more weight make it smaller, never below minFraction.
     */
    public static double zoneScale(double gravity, double kilograms, double perG, double per100kg, double minFraction) {
        double g = Double.isFinite(gravity) ? Math.max(1.0, gravity) : 1.0;
        double kg = Double.isFinite(kilograms) ? Math.max(0.0, kilograms) : 0.0;
        double difficulty = 1.0 + (g - 1.0) * Math.max(0, perG) + kg / 100.0 * Math.max(0, per100kg);
        return Math.max(minFraction, 1.0 / difficulty);
    }

    /** 1.0 at no combo, rising linearly to maxMultiplier at repsForMax successful reps in a row. */
    public static double comboMultiplier(int combo, int repsForMax, double maxMultiplier) {
        if (combo <= 0 || repsForMax <= 0) {
            return 1.0;
        }
        double t = Math.min(1.0, combo / (double) repsForMax);
        return 1.0 + (Math.max(1.0, maxMultiplier) - 1.0) * t;
    }

    /** Gains multiplier from fatigue: 1.0 up to penaltyStart, then falling to 0.2 at 100. */
    public static double fatigueMultiplier(double fatigue, double penaltyStart) {
        if (fatigue <= penaltyStart) {
            return 1.0;
        }
        double t = Math.min(1.0, (fatigue - penaltyStart) / Math.max(1e-6, 100.0 - penaltyStart));
        return 1.0 - 0.8 * t * t;
    }

    public static double quality(int result, double goodQuality) {
        return switch (result) {
            case PERFECT -> 1.0;
            case GOOD -> goodQuality;
            default -> 0.0;
        };
    }

    /**
     * Physique gain with diminishing returns: full speed while low, slowing toward the cap,
     * but never fully zero so long training still nudges it.
     */
    public static double physiqueGain(double base, double current, double max) {
        double left = Math.max(0.0, 1.0 - current / max);
        return base * Math.max(0.05, left);
    }

    /**
     * Ki self-conditioning: the ideal charge window, which a sturdier body (more
     * conditioning) can push further. Returns {low, high} of the window in 0..1.
     */
    public static double[] kiWindow(double conditioning, double zoneScale) {
        double center = 0.45 + 0.35 * Math.min(1.0, conditioning / 1000.0);
        double half = 0.10 * zoneScale;
        return new double[]{Math.max(0.05, center - half), Math.min(0.98, center + half)};
    }

    /** Judges a ki self-conditioning charge on the server from the charge alone. */
    public static int judgeKiCharge(double charge, double conditioning, double zoneScale) {
        double[] w = kiWindow(conditioning, zoneScale);
        if (!Double.isFinite(charge) || charge < w[0] * 0.6) {
            return MISS;
        }
        if (charge >= w[0] && charge <= w[1]) {
            double mid = (w[0] + w[1]) / 2.0;
            return Math.abs(charge - mid) <= (w[1] - w[0]) * 0.25 ? PERFECT : GOOD;
        }
        return charge > w[1] ? MISS : GOOD;
    }
}
