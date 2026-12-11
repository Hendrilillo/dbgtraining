package com.hendrilillo.dbgtraining.physique;

import com.blockyfy.dbgalactic.capability.KiPlayer;
import com.blockyfy.dbgalactic.common.NourishmentFoodData;
import com.blockyfy.dbgalactic.network.DbgNetworking;
import com.hendrilillo.dbgtraining.DbgTraining;
import com.hendrilillo.dbgtraining.TrainingConfig;
import com.hendrilillo.dbgtraining.training.TrainingManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Everything the physique does outside the exercises themselves:
 * fatigue recovery, fat from overeating and fat burned while hungry, the stat
 * effects (melee damage, damage taken, speed, knockback) and moving Dragon Block
 * Galactic's own body Build/Muscle sliders so the change is visible.
 */
@Mod.EventBusSubscriber(modid = DbgTraining.MOD_ID)
public final class PhysiqueManager {

    private static final UUID SPEED_ID = UUID.fromString("5b6f2c1e-8a41-4f0e-9d0b-7f3c1d9e2a11");
    private static final UUID KNOCKBACK_ID = UUID.fromString("5b6f2c1e-8a41-4f0e-9d0b-7f3c1d9e2a12");
    private static final float SLIDER_STEP = 0.01f;

    private PhysiqueManager() { }

    // ------------------------------------------------------------------ periodic

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 20 != 0 || !player.isAlive()) {
            return;
        }
        KiPlayer ki = KiPlayer.get(player).resolve().orElse(null);
        if (ki == null || !ki.isCharacterCreated()) {
            return;
        }
        PhysiqueData data = PhysiqueData.get(player);

        if (!TrainingManager.isTraining(player) && data.fatigue() > 0) {
            boolean resting = player.isSleeping() || player.isPassenger()
                    || (player.isCrouching() && player.getDeltaMovement().horizontalDistanceSqr() < 1.0E-4);
            double perSecond = TrainingConfig.FATIGUE_DECAY_PER_MINUTE.get() / 60.0
                    * (resting ? TrainingConfig.FATIGUE_DECAY_SLEEPING_MULTIPLIER.get() : 1.0);
            data.setFatigue(data.fatigue() - perSecond);
        }

        if (!NourishmentFoodData.foodIndependent(ki) && ki.nourishment().initialized()
                && ki.nourishment().nourishment() + ki.nourishment().reserve() < 100.0) {
            data.add(PhysiqueStat.FAT, -TrainingConfig.FAT_BURN_HUNGRY_PER_MINUTE.get() / 60.0);
        }

        applyAttributes(player, data);
        if (player.tickCount % 100 == 0) {
            applySliders(player, ki, data);
        }
        data.save(player);
    }

    private static void applyAttributes(Player player, PhysiqueData data) {
        double fat = data.get(PhysiqueStat.FAT) / PhysiqueStat.MAX;
        double muscle = data.get(PhysiqueStat.MUSCLE) / PhysiqueStat.MAX;
        double cardio = data.get(PhysiqueStat.CARDIO) / PhysiqueStat.MAX;
        // Starting fat (normal body) costs no speed; only fat above it slows you down.
        double extraFat = Math.max(0, data.get(PhysiqueStat.FAT) - PhysiqueData.STARTING_FAT) / (PhysiqueStat.MAX - PhysiqueData.STARTING_FAT);
        double speed = -TrainingConfig.MAX_FAT_SLOWDOWN.get() * extraFat + TrainingConfig.MAX_CARDIO_SPEEDUP.get() * cardio;
        double knockback = Math.min(1.0, TrainingConfig.MAX_FAT_KNOCKBACK_RESIST.get() * (fat + 0.5 * muscle));
        setModifier(player, Attributes.MOVEMENT_SPEED, SPEED_ID, "dbgtraining physique speed", speed,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
        setModifier(player, Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK_ID, "dbgtraining physique knockback", knockback,
                AttributeModifier.Operation.ADDITION);
    }

    /** Transient modifiers: never saved, re-applied every second, so nothing is left behind. */
    private static void setModifier(LivingEntity entity, Attribute attribute, UUID id, String name, double amount,
                                    AttributeModifier.Operation op) {
        AttributeInstance inst = entity.getAttribute(attribute);
        if (inst == null) {
            return;
        }
        AttributeModifier existing = inst.getModifier(id);
        if (existing != null && Math.abs(existing.getAmount() - amount) < 1.0E-4) {
            return;
        }
        if (existing != null) {
            inst.removeModifier(id);
        }
        if (Math.abs(amount) >= 1.0E-4) {
            inst.addTransientModifier(new AttributeModifier(id, name, amount, op));
        }
    }

    /**
     * Moves the base mod's own Build and Muscle sliders. The player's own choice is
     * kept as the starting point: if they move a slider in the character menu, their new
     * value is taken as the new starting point instead of being fought.
     */
    private static void applySliders(ServerPlayer player, KiPlayer ki, PhysiqueData data) {
        float build = ki.getBodyBuild();
        float muscle = ki.getBodyMuscle();
        float baseBuild = data.baseBuild();
        float baseMuscle = data.baseMuscle();
        float lastBuild = data.lastBuild();
        float lastMuscle = data.lastMuscle();

        if (!TrainingConfig.PHYSIQUE_CHANGES_BODY_SLIDERS.get()) {
            if (baseBuild >= 0f) {
                // Turned off: give the player their own look back (unless they edited it since).
                boolean changed = false;
                if (Math.abs(build - lastBuild) < 0.002f) { ki.setBodyBuild(baseBuild); changed = true; }
                if (Math.abs(muscle - lastMuscle) < 0.002f) { ki.setBodyMuscle(baseMuscle); changed = true; }
                data.setSliders(-1f, -1f, -1f, -1f);
                if (changed) {
                    DbgNetworking.syncToTracking(player);
                }
            }
            return;
        }

        if (baseBuild < 0f || baseMuscle < 0f) {
            baseBuild = build;
            baseMuscle = muscle;
        } else {
            // The player changed a slider since we last wrote it: keep exactly what they picked.
            if (lastBuild >= 0f && Math.abs(build - lastBuild) >= 0.002f) {
                baseBuild = build - (lastBuild - baseBuild);
            }
            if (lastMuscle >= 0f && Math.abs(muscle - lastMuscle) >= 0.002f) {
                baseMuscle = muscle - (lastMuscle - baseMuscle);
            }
        }

        double range = TrainingConfig.BODY_SLIDER_RANGE.get();
        double fat = data.get(PhysiqueStat.FAT);
        double fatOffset = fat >= PhysiqueData.STARTING_FAT
                ? (fat - PhysiqueData.STARTING_FAT) / (PhysiqueStat.MAX - PhysiqueData.STARTING_FAT)
                : -0.35 * (PhysiqueData.STARTING_FAT - fat) / PhysiqueData.STARTING_FAT;
        double muscleOffset = data.get(PhysiqueStat.MUSCLE) / PhysiqueStat.MAX - (fat < 60 ? 0.1 : 0.0);
        float targetBuild = clamp01((float) (baseBuild + range * fatOffset));
        float targetMuscle = clamp01((float) (baseMuscle + range * muscleOffset));

        boolean changed = false;
        if (Math.abs(targetBuild - build) >= SLIDER_STEP) {
            ki.setBodyBuild(targetBuild);
            build = targetBuild;
            changed = true;
        }
        if (Math.abs(targetMuscle - muscle) >= SLIDER_STEP) {
            ki.setBodyMuscle(targetMuscle);
            muscle = targetMuscle;
            changed = true;
        }
        data.setSliders(baseBuild, baseMuscle, build, muscle);
        if (changed) {
            DbgNetworking.syncToTracking(player);
        }
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    // ------------------------------------------------------------------ food

    @SubscribeEvent
    public static void onFinishEating(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        FoodProperties food = event.getItem().getFoodProperties(player);
        if (food == null || food.getNutrition() <= 0) {
            return;
        }
        KiPlayer ki = KiPlayer.get(player).resolve().orElse(null);
        if (ki == null || !ki.isCharacterCreated()) {
            return;
        }
        PhysiqueData data = PhysiqueData.get(player);
        data.setFatigue(data.fatigue() - TrainingConfig.FATIGUE_RELIEF_PER_FOOD_POINT.get() * food.getNutrition());
        // Overeating: food eaten while the reserve is already well stocked becomes fat.
        if (!NourishmentFoodData.foodIndependent(ki) && ki.nourishment().reserve() >= 150.0) {
            data.add(PhysiqueStat.FAT, TrainingConfig.FAT_PER_SURPLUS_POINT.get() * food.getNutrition());
        }
        data.save(player);
    }

    // ------------------------------------------------------------------ combat

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHurt(LivingHurtEvent event) {
        if (event.isCanceled() || event.getAmount() <= 0f
                || event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return; // /kill and the void stay exact
        }
        float amount = event.getAmount();
        // Attacker: muscle hits harder with direct (melee) hits only.
        if (event.getSource().getEntity() instanceof ServerPlayer attacker
                && event.getSource().getDirectEntity() == attacker && attacker != event.getEntity()) {
            PhysiqueData a = PhysiqueData.get(attacker);
            double mult = 1.0 + TrainingConfig.MAX_MELEE_BONUS.get() * a.get(PhysiqueStat.MUSCLE) / PhysiqueStat.MAX;
            if (a.fatigue() >= 90.0) {
                mult -= TrainingConfig.OVERTRAINED_DAMAGE_PENALTY.get();
            }
            amount *= (float) Math.max(0.1, mult);
        }
        // Victim: fat and ki conditioning soak a little of every hit.
        if (event.getEntity() instanceof ServerPlayer victim) {
            PhysiqueData v = PhysiqueData.get(victim);
            double soak = 0.5 * v.get(PhysiqueStat.FAT) / PhysiqueStat.MAX + 0.5 * v.get(PhysiqueStat.CONDITIONING) / PhysiqueStat.MAX;
            amount *= (float) (1.0 - TrainingConfig.MAX_DAMAGE_REDUCTION.get() * Math.min(1.0, soak));
        }
        if (amount != event.getAmount()) {
            event.setAmount(amount);
        }
    }
}
