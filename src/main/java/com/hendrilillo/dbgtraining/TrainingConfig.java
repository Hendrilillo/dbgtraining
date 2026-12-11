package com.hendrilillo.dbgtraining;

import com.hendrilillo.dbgtraining.training.Exercise;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.EnumMap;
import java.util.Map;

/**
 * Every number that shapes how fast training pays off lives here (config/dbgtraining-common.toml).
 *
 * Base-power growth follows Dragon Block Galactic's own practice rules: training pays once
 * per second through TrainingRewards.grantPracticeGrowth (the same channel as charging ki
 * and melee practice, so they never stack), sized from the base mod's own
 * chargeTrainingGrowthFraction server setting, times its location multiplier (gravity,
 * weights, Gravity Machine regulator, Time Chamber, dinosaur meat), then scaled by
 * sqrt(basePower / 30) and the Legendary bonus by the base mod itself.
 */
public final class TrainingConfig {

    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.DoubleValue GLOBAL_GROWTH_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue COMBO_MAX_MULTIPLIER;
    public static final ForgeConfigSpec.IntValue COMBO_REPS_FOR_MAX;
    public static final ForgeConfigSpec.DoubleValue GOOD_QUALITY;
    public static final ForgeConfigSpec.DoubleValue GRAVITY_DIFFICULTY_PER_G;
    public static final ForgeConfigSpec.DoubleValue WEIGHT_DIFFICULTY_PER_100KG;
    public static final ForgeConfigSpec.DoubleValue MIN_ZONE_FRACTION;

    public static final Map<Exercise, ForgeConfigSpec.DoubleValue> PRACTICE_RATE = new EnumMap<>(Exercise.class);
    public static final Map<Exercise, ForgeConfigSpec.DoubleValue> STAMINA_COST = new EnumMap<>(Exercise.class);
    public static final Map<Exercise, ForgeConfigSpec.DoubleValue> FATIGUE_PER_REP = new EnumMap<>(Exercise.class);

    public static final ForgeConfigSpec.DoubleValue FATIGUE_PER_FAIL;
    public static final ForgeConfigSpec.DoubleValue FATIGUE_DECAY_PER_MINUTE;
    public static final ForgeConfigSpec.DoubleValue FATIGUE_DECAY_SLEEPING_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue FATIGUE_RELIEF_PER_FOOD_POINT;
    public static final ForgeConfigSpec.DoubleValue FATIGUE_PENALTY_START;
    public static final ForgeConfigSpec.DoubleValue OVERTRAINED_DAMAGE_PENALTY;

    public static final ForgeConfigSpec.DoubleValue KI_BLAST_KI_COST;
    public static final ForgeConfigSpec.DoubleValue MENTAL_RATE;
    public static final ForgeConfigSpec.DoubleValue MENTAL_DRAW_SHARE;
    public static final ForgeConfigSpec.DoubleValue MENTAL_FATIGUE_COST;
    public static final ForgeConfigSpec.DoubleValue KI_BLAST_MAX_HEALTH_FRACTION;

    public static final ForgeConfigSpec.DoubleValue PHYSIQUE_GAIN_PER_REP;
    public static final ForgeConfigSpec.DoubleValue FAT_PER_SURPLUS_POINT;
    public static final ForgeConfigSpec.DoubleValue FAT_BURN_PER_REP;
    public static final ForgeConfigSpec.DoubleValue FAT_BURN_HUNGRY_PER_MINUTE;
    public static final ForgeConfigSpec.DoubleValue BULK_TO_MUSCLE_BONUS;
    public static final ForgeConfigSpec.DoubleValue MAX_MELEE_BONUS;
    public static final ForgeConfigSpec.DoubleValue MAX_DAMAGE_REDUCTION;
    public static final ForgeConfigSpec.DoubleValue MAX_FAT_SLOWDOWN;
    public static final ForgeConfigSpec.DoubleValue MAX_CARDIO_SPEEDUP;
    public static final ForgeConfigSpec.DoubleValue MAX_FAT_KNOCKBACK_RESIST;
    public static final ForgeConfigSpec.BooleanValue PHYSIQUE_CHANGES_BODY_SLIDERS;
    public static final ForgeConfigSpec.DoubleValue BODY_SLIDER_RANGE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("General training rewards and difficulty.").push("training");
        GLOBAL_GROWTH_MULTIPLIER = b.comment("Multiplies all base-power growth from exercises (on top of Dragon Block Galactic's",
                        "own chargeTrainingGrowthFraction, which sets the base rate for charging ki and for these exercises).")
                .defineInRange("globalGrowthMultiplier", 1.0, 0.0, 1000.0);
        COMBO_MAX_MULTIPLIER = b.comment("Growth multiplier reached at a full combo of successful reps in a row.")
                .defineInRange("comboPeakMultiplier", 1.5, 1.0, 10.0);
        COMBO_REPS_FOR_MAX = b.comment("Successful reps in a row needed to reach the full combo multiplier.")
                .defineInRange("comboRepsForPeak", 15, 1, 1000);
        GOOD_QUALITY = b.comment("Reward of a 'good' rep compared to a 'perfect' one (1.0).")
                .defineInRange("goodRepQuality", 0.6, 0.0, 1.0);
        GRAVITY_DIFFICULTY_PER_G = b.comment("How much each extra G of felt gravity shrinks the minigame's success zone.",
                        "The zone is divided by (1 + extraG * this + weight term).")
                .defineInRange("gravityDifficultyPerG", 0.012, 0.0, 1.0);
        WEIGHT_DIFFICULTY_PER_100KG = b.comment("Same as above, per 100 kg of worn weighted gear (plus the held dumbbell for curls).")
                .defineInRange("weightDifficultyPer100kg", 0.15, 0.0, 10.0);
        MIN_ZONE_FRACTION = b.comment("The success zone never gets smaller than this fraction of its normal size.")
                .defineInRange("minZoneFraction", 0.25, 0.05, 1.0);

        for (Exercise e : Exercise.values()) {
            b.push(e.configKey());
            PRACTICE_RATE.put(e, b.comment("Growth per second of perfect training compared to charging ki at the same spot (1.0 = the same).")
                    .defineInRange("rateVsKiCharge", e.defaultRate, 0.0, 100.0));
            STAMINA_COST.put(e, b.comment("Fraction of max stamina one rep costs (scaled up by felt gravity).")
                    .defineInRange("staminaCost", e.defaultStaminaCost, 0.0, 1.0));
            FATIGUE_PER_REP.put(e, b.comment("Training fatigue (0-100) one rep adds.")
                    .defineInRange("fatiguePerRep", e.defaultFatigue, 0.0, 100.0));
            b.pop();
        }
        b.pop();

        b.comment("Fatigue / overtraining. 0 = fresh, 100 = can't train.").push("fatigue");
        FATIGUE_PER_FAIL = b.defineInRange("fatiguePerFailedRep", 0.9, 0.0, 100.0);
        FATIGUE_DECAY_PER_MINUTE = b.comment("Fatigue recovered per minute while not training.")
                .defineInRange("decayPerMinute", 6.0, 0.0, 100.0);
        FATIGUE_DECAY_SLEEPING_MULTIPLIER = b.comment("Recovery multiplier while sleeping or sitting still.")
                .defineInRange("restingMultiplier", 4.0, 1.0, 100.0);
        FATIGUE_RELIEF_PER_FOOD_POINT = b.comment("Fatigue removed per hunger point of food eaten.")
                .defineInRange("reliefPerFoodPoint", 0.75, 0.0, 100.0);
        FATIGUE_PENALTY_START = b.comment("Above this fatigue, gains start shrinking (down to 20% at 100).")
                .defineInRange("penaltyStart", 60.0, 0.0, 100.0);
        OVERTRAINED_DAMAGE_PENALTY = b.comment("Melee damage lost while overtrained (fatigue >= 90).")
                .defineInRange("overtrainedDamagePenalty", 0.15, 0.0, 1.0);
        b.pop();

        b.comment("Ki self-conditioning.").push("kiConditioning");
        KI_BLAST_KI_COST = b.comment("Fraction of max ki a full charge costs.")
                .defineInRange("kiCostAtFullCharge", 0.08, 0.0, 1.0);
        KI_BLAST_MAX_HEALTH_FRACTION = b.comment("Damage of a full overcharge as a fraction of max health. Never lethal: it stops at 30% health.")
                .defineInRange("fullChargeHealthFraction", 0.35, 0.0, 1.0);
        b.pop();

        b.comment("Mental training: meditate, then fight a Dragon Block Galactic NPC in the mind void.").push("mental");
        MENTAL_RATE = b.comment("Growth per second of fight for a win at even difficulty, compared to charging ki (4.0 = four times).",
                        "Seconds counted are clamped to 30-300; difficulty multiplies it (easy 0.6, even 1, hard 1.6, extreme 2.5).")
                .defineInRange("rateVsKiCharge", 4.0, 0.0, 1000.0);
        MENTAL_DRAW_SHARE = b.comment("Share of the win reward when the 5 minutes run out.")
                .defineInRange("drawShare", 0.2, 0.0, 1.0);
        MENTAL_FATIGUE_COST = b.comment("Fatigue a mental fight costs (a win costs 70% of it). You can't start one without room for it.")
                .defineInRange("fatigueCost", 35.0, 0.0, 100.0);
        b.pop();

        b.comment("Body physique. Muscle, fat, endurance, cardio and conditioning run 0-1000.").push("physique");
        PHYSIQUE_GAIN_PER_REP = b.comment("Physique points a perfect rep gives its stat before diminishing returns.")
                .defineInRange("gainPerRep", 0.9, 0.0, 100.0);
        FAT_PER_SURPLUS_POINT = b.comment("Fat gained per point of food eaten while your Dragon Block Galactic food reserve is already high.")
                .defineInRange("fatPerSurplusPoint", 0.8, 0.0, 100.0);
        FAT_BURN_PER_REP = b.comment("Fat burned per rep (pull-ups burn double).")
                .defineInRange("fatBurnPerRep", 0.35, 0.0, 100.0);
        FAT_BURN_HUNGRY_PER_MINUTE = b.comment("Fat burned per minute while you need food.")
                .defineInRange("fatBurnHungryPerMinute", 2.0, 0.0, 100.0);
        BULK_TO_MUSCLE_BONUS = b.comment("Extra muscle gain per 1000 fat when lifting (the 'bulk then build' path to a robust body).")
                .defineInRange("bulkToMuscleBonus", 0.8, 0.0, 10.0);
        MAX_MELEE_BONUS = b.comment("Extra melee damage at 1000 muscle.")
                .defineInRange("maxMeleeBonus", 0.25, 0.0, 10.0);
        MAX_DAMAGE_REDUCTION = b.comment("Damage reduction at 1000 fat + conditioning combined (each gives half).")
                .defineInRange("maxDamageReduction", 0.15, 0.0, 0.9);
        MAX_FAT_SLOWDOWN = b.comment("Movement speed lost at 1000 fat.")
                .defineInRange("maxFatSlowdown", 0.15, 0.0, 0.9);
        MAX_CARDIO_SPEEDUP = b.comment("Movement speed gained at 1000 cardio.")
                .defineInRange("maxCardioSpeedup", 0.10, 0.0, 2.0);
        MAX_FAT_KNOCKBACK_RESIST = b.comment("Knockback resistance at 1000 fat (plus half as much from muscle).")
                .defineInRange("maxFatKnockbackResist", 0.4, 0.0, 1.0);
        PHYSIQUE_CHANGES_BODY_SLIDERS = b.comment("Move Dragon Block Galactic's own body Build and Muscle sliders with your physique.",
                        "Your own slider choice is kept as the starting point and edits in the character menu are respected.")
                .define("changesBodySliders", true);
        BODY_SLIDER_RANGE = b.comment("How far physique can push each slider from your own choice (sliders run 0-1).")
                .defineInRange("bodySliderRange", 0.45, 0.0, 1.0);
        b.pop();

        SPEC = b.build();
    }

    private TrainingConfig() { }
}
