package com.hendrilillo.dbgtraining.physique;

/**
 * The visible body category, derived from muscle and fat only (never stored).
 * Robust = the "gain weight, then turn it into muscle" goal from the design.
 */
public enum BodyState {
    SKINNY, NORMAL, ATHLETIC, MUSCULAR, VERY_MUSCULAR, CHUBBY, OBESE, ROBUST;

    public static BodyState of(double muscle, double fat) {
        if (muscle >= 550 && fat >= 300) {
            return ROBUST;
        }
        if (fat >= 650) {
            return OBESE;
        }
        if (fat >= 400) {
            return CHUBBY;
        }
        if (muscle >= 750) {
            return VERY_MUSCULAR;
        }
        if (muscle >= 450) {
            return MUSCULAR;
        }
        if (muscle >= 200) {
            return ATHLETIC;
        }
        if (fat < 60 && muscle < 80) {
            return SKINNY;
        }
        return NORMAL;
    }

    public String translationKey() {
        return "body.dbgtraining." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
