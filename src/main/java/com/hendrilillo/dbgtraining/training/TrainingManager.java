package com.hendrilillo.dbgtraining.training;

import com.blockyfy.dbgalactic.capability.KiPlayer;
import com.blockyfy.dbgalactic.common.DbgGravity;
import com.blockyfy.dbgalactic.Config;
import com.blockyfy.dbgalactic.common.TrainingFeedback;
import com.blockyfy.dbgalactic.common.TrainingRewards;
import com.hendrilillo.dbgtraining.DbgTraining;
import com.hendrilillo.dbgtraining.TrainingConfig;
import com.hendrilillo.dbgtraining.item.DumbbellItem;
import com.hendrilillo.dbgtraining.network.Net;
import com.hendrilillo.dbgtraining.network.Packets;
import com.hendrilillo.dbgtraining.physique.PhysiqueData;
import com.hendrilillo.dbgtraining.physique.PhysiqueStat;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Server side of the training system. The server owns every session: it checks the
 * requirements, rate-limits reps, pays stamina/ki/fatigue, grants growth through
 * Dragon Block Galactic's own TrainingRewards, and ends the session on any way out
 * (stop, damage, moving away, death, logout, dimension change, exhaustion, idling).
 *
 * The client judges the minigame's timing (so ping can't ruin it), but it can never
 * earn faster than one rep per Exercise.minRepTicks, and the ki exercise is judged on
 * the server from the charge value alone.
 *
 * Growth works like Dragon Block Galactic's own practice: each good rep adds the growth
 * for the time it represents to a small pot, and the pot is paid once per second through
 * TrainingRewards.grantPracticeGrowth. That is the same once-a-second channel charging ki
 * and melee practice use, so training never stacks with them; the base mod then applies
 * sqrt(basePower / 30), the Legendary bonus, its own "+growth" popup and the sync.
 */
@Mod.EventBusSubscriber(modid = DbgTraining.MOD_ID)
public final class TrainingManager {

    public enum EndReason { STOPPED, EXHAUSTED, OVERTRAINED, INTERRUPTED, MOVED, IDLE, FAILED, NO_KI, LOST_REQUIREMENT }

    public static final TagKey<Block> PULL_UP_BARS = TagKey.create(Registries.BLOCK, new ResourceLocation(DbgTraining.MOD_ID, "pull_up_bars"));

    private static final int IDLE_TIMEOUT_TICKS = 20 * 30;
    private static final double MAX_DRIFT_SQ = 1.5 * 1.5;
    private static final int PLANK_MISSES_TO_FAIL = 2;

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, Long> LAST_REFUSAL = new HashMap<>();
    /** Set while this addon hurts a player on purpose, so the hit doesn't end their session. */
    private static boolean selfInflicted;

    private TrainingManager() { }

    private static final class Session {
        final Exercise exercise;
        final Vec3 start;
        final ResourceKey<Level> dimension;
        final long startTick;
        final double zoneScale;
        final float strain;
        long lastRepTick;
        int reps;
        int perfects;
        int combo;
        int missStreak;
        long growth;
        int lastResult = -1;
        /** Growth earned by reps and not paid yet (base mod "nominal" value, before normalising). */
        double pending;
        long lastPayoutTick;
        /** Hanging from a pull-up bar block: held at this point, no floor needed. Null otherwise. */
        Vec3 hangAt;

        Session(Exercise exercise, Vec3 start, ResourceKey<Level> dimension, long now, double zoneScale, float strain) {
            this.exercise = exercise;
            this.start = start;
            this.dimension = dimension;
            this.startTick = now;
            this.lastRepTick = now;
            this.lastPayoutTick = now;
            this.zoneScale = zoneScale;
            this.strain = strain;
        }
    }

    public static boolean isTraining(Player player) {
        return SESSIONS.containsKey(player.getUUID());
    }

    // ------------------------------------------------------------------ start / stop

    public static void start(ServerPlayer player, int exerciseId) {
        start(player, exerciseId, null);
    }

    /**
     * Is this hanging spot taken? By another player already hanging there, or by anyone
     * standing in the space they would hang in.
     */
    public static boolean hangOccupied(ServerPlayer player, Vec3 hangAt) {
        for (Map.Entry<UUID, Session> e : SESSIONS.entrySet()) {
            Vec3 other = e.getValue().hangAt;
            if (other != null && !e.getKey().equals(player.getUUID()) && other.distanceToSqr(hangAt) < 0.25) {
                return true;
            }
        }
        net.minecraft.world.phys.AABB space = new net.minecraft.world.phys.AABB(
                hangAt.x - 0.3, hangAt.y, hangAt.z - 0.3, hangAt.x + 0.3, hangAt.y + 1.8, hangAt.z + 0.3);
        return !player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, space,
                other -> other != player && !other.isSpectator()).isEmpty();
    }

    /** Grabs a pull-up bar: hangs the player at the given point (feet) and starts pull-ups. */
    public static void startHanging(ServerPlayer player, Vec3 hangAt) {
        if (isTraining(player)) {
            return;
        }
        player.connection.teleport(hangAt.x, hangAt.y, hangAt.z, player.getYRot(), player.getXRot());
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0f;
        start(player, Exercise.PULL_UPS.ordinal(), hangAt);
    }

    private static void start(ServerPlayer player, int exerciseId, Vec3 hangAt) {
        Exercise exercise = Exercise.byId(exerciseId);
        KiPlayer ki = KiPlayer.get(player).resolve().orElse(null);
        if (exercise == null || ki == null) {
            return;
        }
        Session current = SESSIONS.get(player.getUUID());
        if (current != null) {
            if (current.exercise == exercise) {
                return;
            }
            stop(player, EndReason.STOPPED);
        }
        Component refusal = refusal(player, ki, exercise, hangAt != null);
        if (refusal != null) {
            refuse(player, refusal);
            return;
        }
        double gravity = gravity(player);
        double kg = kilograms(player, ki, exercise);
        double zone = TrainingMath.zoneScale(gravity, kg, TrainingConfig.GRAVITY_DIFFICULTY_PER_G.get(),
                TrainingConfig.WEIGHT_DIFFICULTY_PER_100KG.get(), TrainingConfig.MIN_ZONE_FRACTION.get());
        float strain = (float) Math.min(1.0, 1.0 - zone + (gravity - 1.0) / 200.0);
        long now = player.serverLevel().getGameTime();
        Session session = new Session(exercise, hangAt != null ? hangAt : player.position(), player.level().dimension(), now, zone, strain);
        session.hangAt = hangAt;
        SESSIONS.put(player.getUUID(), session);
        PhysiqueData data = PhysiqueData.get(player);
        sendSession(player, session, 0, data, EndReason.STOPPED);
        Net.toTrackingAndSelf(player, new Packets.AnimS2C(player.getUUID(), exercise.ordinal(), 0, strain));
    }

    public static void stop(ServerPlayer player, EndReason reason) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) {
            return;
        }
        payOut(player, session, player.serverLevel().getGameTime());
        SESSIONS.remove(player.getUUID());
        PhysiqueData data = PhysiqueData.get(player);
        sendSession(player, session, 2, data, reason);
        Net.toTrackingAndSelf(player, new Packets.AnimS2C(player.getUUID(), -1, 0, 0f));
        if (session.reps > 0) {
            player.sendSystemMessage(Component.translatable("msg.dbgtraining.summary",
                    Component.translatable(session.exercise.translationKey()),
                    session.reps, session.perfects, TrainingRewards.formatGrowth(session.growth))
                    .withStyle(ChatFormatting.GOLD));
        }
        if (reason != EndReason.STOPPED) {
            player.displayClientMessage(Component.translatable("end.dbgtraining." + reason.name().toLowerCase(java.util.Locale.ROOT))
                    .withStyle(ChatFormatting.YELLOW), true);
        }
    }

    /** Drops a session with no messages (logout, death, server stop). */
    private static void discard(Player player) {
        Session session = SESSIONS.remove(player.getUUID());
        if (session != null && player instanceof ServerPlayer sp && !sp.hasDisconnected()) {
            Net.toTrackingAndSelf(sp, new Packets.AnimS2C(sp.getUUID(), -1, 0, 0f));
        }
    }

    private static Component refusal(ServerPlayer player, KiPlayer ki, Exercise exercise) {
        return refusal(player, ki, exercise, false);
    }

    private static Component refusal(ServerPlayer player, KiPlayer ki, Exercise exercise, boolean hanging) {
        if (!ki.isCharacterCreated()) {
            return Component.translatable("refuse.dbgtraining.no_character");
        }
        if (player.isSpectator() || !player.isAlive() || player.isPassenger() || player.isSleeping()
                || com.hendrilillo.dbgtraining.mental.MentalManager.isBusy(player)
                || com.hendrilillo.dbgtraining.mental.MentalManager.inMindVoid(player)) {
            return Component.translatable("refuse.dbgtraining.cannot_now");
        }
        if ((!hanging && !grounded(player)) || player.isInWater()) {
            return Component.translatable("refuse.dbgtraining.need_ground");
        }
        if (PhysiqueData.get(player).fatigue() >= 100.0) {
            return Component.translatable("refuse.dbgtraining.overtrained");
        }
        if (ki.isExhausted() || ki.getCurrentStamina() < staminaCost(ki, exercise, gravity(player))) {
            return Component.translatable("refuse.dbgtraining.exhausted");
        }
        if (exercise == Exercise.DUMBBELLS && !(player.getMainHandItem().getItem() instanceof DumbbellItem)) {
            return Component.translatable("refuse.dbgtraining.need_dumbbell");
        }
        if (exercise == Exercise.PULL_UPS && !barOverhead(player)) {
            return Component.translatable("refuse.dbgtraining.need_bar");
        }
        if (exercise == Exercise.KI_CONDITIONING && ki.getCurrentKi() < kiCost(ki, 0.5)) {
            return Component.translatable("refuse.dbgtraining.need_ki");
        }
        return null;
    }

    /** Refusal messages are rate-limited so a spammy client can't flood its own chat. */
    private static void refuse(ServerPlayer player, Component message) {
        long now = player.serverLevel().getGameTime();
        Long last = LAST_REFUSAL.get(player.getUUID());
        if (last != null && now - last < 10) {
            return;
        }
        LAST_REFUSAL.put(player.getUUID(), now);
        player.displayClientMessage(message.copy().withStyle(ChatFormatting.RED), true);
    }

    // ------------------------------------------------------------------ reps

    public static void rep(ServerPlayer player, int clientResult, float value) {
        Session s = SESSIONS.get(player.getUUID());
        KiPlayer ki = KiPlayer.get(player).resolve().orElse(null);
        if (s == null || ki == null) {
            return;
        }
        long now = player.serverLevel().getGameTime();
        if (now - s.lastRepTick < s.exercise.minRepTicks) {
            return; // faster than any real rep: ignored, not punished (could be lag bunching)
        }
        PhysiqueData data = PhysiqueData.get(player);
        double gravity = gravity(player);

        // Requirements can disappear mid-session (dumbbell dropped, bar broken).
        if ((s.exercise == Exercise.DUMBBELLS && !(player.getMainHandItem().getItem() instanceof DumbbellItem))
                || (s.exercise == Exercise.PULL_UPS && !barOverhead(player))) {
            stop(player, EndReason.LOST_REQUIREMENT);
            return;
        }

        int stamina = staminaCost(ki, s.exercise, gravity);
        if (ki.isExhausted() || ki.getCurrentStamina() < stamina) {
            stop(player, EndReason.EXHAUSTED);
            return;
        }

        int result;
        float charge = Float.isFinite(value) ? Math.max(0f, Math.min(1f, value)) : 0f;
        if (s.exercise == Exercise.KI_CONDITIONING) {
            int kiNeeded = kiCost(ki, charge);
            if (ki.getCurrentKi() < kiNeeded) {
                stop(player, EndReason.NO_KI);
                return;
            }
            ki.setCurrentKi(ki.getCurrentKi() - kiNeeded);
            result = TrainingMath.judgeKiCharge(charge, data.get(PhysiqueStat.CONDITIONING), s.zoneScale);
            selfBlast(player, charge, result);
        } else {
            result = Math.max(TrainingMath.MISS, Math.min(TrainingMath.PERFECT, clientResult));
        }

        ki.setCurrentStamina(ki.getCurrentStamina() - stamina);
        s.lastRepTick = now;
        s.lastResult = result;
        double quality = TrainingMath.quality(result, TrainingConfig.GOOD_QUALITY.get());

        if (quality > 0) {
            s.reps++;
            s.combo++;
            s.missStreak = 0;
            if (result == TrainingMath.PERFECT) {
                s.perfects++;
            }
            double gym = gymFactor(player, ki, s.exercise, quality);
            double combo = TrainingMath.comboMultiplier(s.combo, TrainingConfig.COMBO_REPS_FOR_MAX.get(),
                    TrainingConfig.COMBO_MAX_MULTIPLIER.get());
            double fatigueMult = TrainingMath.fatigueMultiplier(data.fatigue(), TrainingConfig.FATIGUE_PENALTY_START.get());
            double perSecond = practicePerSecond(s.exercise) * gym;
            s.pending += perSecond * s.exercise.secondsPerRep * quality * combo * fatigueMult;
            // No banking: at most three seconds of training wait in the pot.
            s.pending = Math.min(s.pending, perSecond * TrainingConfig.COMBO_MAX_MULTIPLIER.get() * 3.0);
            applyPhysique(ki, data, s.exercise, quality * fatigueMult, gym);
            data.setFatigue(data.fatigue() + TrainingConfig.FATIGUE_PER_REP.get(s.exercise).get() * gravityFatigue(gravity));
            feedback(player, result, data.fatigue());
        } else {
            s.combo = 0;
            s.missStreak++;
            data.setFatigue(data.fatigue() + TrainingConfig.FATIGUE_PER_FAIL.get() * gravityFatigue(gravity));
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_WEAK,
                    SoundSource.PLAYERS, 0.6f, 0.7f);
        }
        data.save(player);

        Net.toTrackingAndSelf(player, new Packets.AnimS2C(player.getUUID(), s.exercise.ordinal(), quality > 0 ? 1 : 2, s.strain));
        sendSession(player, s, 1, data, EndReason.STOPPED);

        if (data.fatigue() >= 100.0) {
            stop(player, EndReason.OVERTRAINED);
        } else if (s.exercise == Exercise.PLANK && s.missStreak >= PLANK_MISSES_TO_FAIL) {
            stop(player, EndReason.FAILED);
        }
    }

    private static void applyPhysique(KiPlayer ki, PhysiqueData data, Exercise exercise, double quality, double gym) {
        double base = TrainingConfig.PHYSIQUE_GAIN_PER_REP.get() * quality * (1.0 + 0.5 * Math.max(0, gym - 1.0));
        PhysiqueStat stat = exercise.stat;
        if (stat == PhysiqueStat.MUSCLE) {
            double fat = data.get(PhysiqueStat.FAT);
            // Bulk then build: lifting with extra mass turns part of it into muscle, faster.
            base *= 1.0 + TrainingConfig.BULK_TO_MUSCLE_BONUS.get() * fat / PhysiqueStat.MAX;
            if (!ki.nourishment().hasFood() && !com.blockyfy.dbgalactic.common.NourishmentFoodData.foodIndependent(ki)) {
                base *= 0.5; // muscle needs food
            }
            double gain = TrainingMath.physiqueGain(base, data.get(stat), PhysiqueStat.MAX);
            data.add(stat, gain);
            if (fat > 300) {
                data.add(PhysiqueStat.FAT, -gain * 0.5);
            }
        } else {
            data.add(stat, TrainingMath.physiqueGain(base, data.get(stat), PhysiqueStat.MAX));
        }
        double burn = TrainingConfig.FAT_BURN_PER_REP.get() * quality * (exercise == Exercise.PULL_UPS ? 2.0 : 1.0);
        data.add(PhysiqueStat.FAT, -burn);
    }

    /**
     * Nominal growth per second of perfect training before the location multiplier: the base
     * mod's own ki-charge practice value (its chargeTrainingGrowthFraction server setting)
     * times this exercise's rate and the global multiplier.
     */
    static double practicePerSecond(Exercise exercise) {
        double fraction = Config.chargeTrainingGrowthFraction();
        return Math.max(0.0, fraction) * TrainingConfig.PRACTICE_RATE.get(exercise).get()
                * TrainingConfig.GLOBAL_GROWTH_MULTIPLIER.get();
    }

    /**
     * Pays the pot through the base mod's practice channel: at most once a second, shared with
     * charging ki and melee practice. If that second was already claimed (say, by charging ki),
     * the pot waits for the next one. Legacy (Training Points) characters get TP the way the
     * base mod's own charge training gives them.
     */
    private static void payOut(ServerPlayer player, Session s, long now) {
        if (s.pending <= 0.0 || now - s.lastPayoutTick < 20) {
            return;
        }
        KiPlayer ki = KiPlayer.get(player).resolve().orElse(null);
        if (ki == null || !ki.isCharacterCreated()) {
            return;
        }
        long serverTick = player.server.overworld().getGameTime();
        if (ki.usesBasePowerProgression()) {
            if (!ki.acceptsGrowth()) {
                s.pending = 0.0; // the base mod isn't taking growth right now
                return;
            }
            long applied = TrainingRewards.grantPracticeGrowth(ki, s.pending, serverTick);
            if (applied <= 0L) {
                return; // this second already went to another practice; try again next second
            }
            s.growth += applied;
            TrainingFeedback.creditGrowth(player, applied, false);
        } else {
            int tp = Math.max(1, TrainingRewards.timeChannelFloor(ki.getStatUpCost(), s.pending));
            int applied = ki.addTrainingPoints(tp);
            TrainingFeedback.credit(player, applied, false);
        }
        s.pending = 0.0;
        s.lastPayoutTick = now;
    }

    /** Base power per minute of perfect, full-combo training here (for the menu). */
    static double perMinuteEstimate(ServerPlayer player, KiPlayer ki, Exercise exercise) {
        double nominal = practicePerSecond(exercise) * gymFactor(player, ki, exercise, 1.0)
                * TrainingConfig.COMBO_MAX_MULTIPLIER.get() * 60.0;
        return legendary(ki) * TrainingRewards.normalizedGrowth(ki.getBasePower(), nominal) / 1_000_000.0;
    }

    /** What charging ki pays per minute at the same spot, for comparison. */
    static double chargePerMinute(ServerPlayer player, KiPlayer ki) {
        double nominal = Config.chargeTrainingGrowthFraction() * DbgGravity.practiceGrowthMultiplierFor(player) * 60.0;
        return legendary(ki) * TrainingRewards.normalizedGrowth(ki.getBasePower(), nominal) / 1_000_000.0;
    }

    private static double legendary(KiPlayer ki) {
        return ki.isLegendary() ? Math.max(1.0, Config.legendaryTrainingMultiplier()) : 1.0;
    }

    /**
     * The base mod's own gym multiplier (gravity machine, Hyperbolic Time Chamber, worn
     * weights, acclimation, ki release, dinosaur meat). A well-performed rep counts as full
     * effort even without powering up, so the larger of the two readings is used.
     */
    static double gymFactor(ServerPlayer player, KiPlayer ki, Exercise exercise, double effort) {
        double nativeFactor = DbgGravity.practiceGrowthMultiplierFor(player);
        double ours = TrainingRewards.practiceGrowthFactor(DbgGravity.baseGravity(player), kilograms(player, ki, exercise),
                DbgGravity.acclimationRatio(player), effort, 1.0, 1.0);
        double f = Math.max(nativeFactor, ours);
        // A training mat underfoot makes floor work 10% better.
        if (exercise != Exercise.PULL_UPS && exercise != Exercise.DUMBBELLS
                && player.level().getBlockState(player.blockPosition()).is(com.hendrilillo.dbgtraining.block.ModBlocks.TRAINING_MAT.get())) {
            f *= 1.1;
        }
        return Double.isFinite(f) && f > 0 ? f : 1.0;
    }

    private static double gravity(ServerPlayer player) {
        double g = DbgGravity.baseGravity(player);
        return Double.isFinite(g) ? Math.max(1.0, g) : 1.0;
    }

    private static double gravityFatigue(double gravity) {
        return 1.0 + Math.min(2.0, (gravity - 1.0) * 0.01);
    }

    static double kilograms(ServerPlayer player, KiPlayer ki, Exercise exercise) {
        // Carried dumbbells (the one in hand included) are already part of the base mod's weight.
        double kg = ki.totalWeightKg();
        return Double.isFinite(kg) ? Math.max(0, kg) : 0;
    }

    private static int staminaCost(KiPlayer ki, Exercise exercise, double gravity) {
        double frac = TrainingConfig.STAMINA_COST.get(exercise).get() * (1.0 + Math.min(2.0, (gravity - 1.0) * 0.02));
        return (int) Math.ceil(Math.max(0, ki.getMaxStamina()) * frac);
    }

    private static int kiCost(KiPlayer ki, double charge) {
        return (int) Math.ceil(Math.max(0, ki.getMaxKi()) * TrainingConfig.KI_BLAST_KI_COST.get() * Math.max(0.1, charge));
    }

    /**
     * Standing on something solid. Flight flags (vanilla's or Dragon Block Galactic's ki
     * flight) can stay switched on after landing, and a hovering flyer may never report
     * onGround, so this asks the world instead: is there ground within a quarter block
     * under the feet?
     */
    public static boolean grounded(Player player) {
        if (player.onGround()) {
            return true;
        }
        return !player.level().noCollision(player, player.getBoundingBox().move(0, -0.25, 0));
    }

    public static boolean barOverhead(Player player) {
        BlockPos feet = player.blockPosition();
        // dy 0-1: standing inside a pull-up bar frame; 2-3: iron bars / chain overhead.
        for (int dy = 0; dy <= 3; dy++) {
            if (player.level().getBlockState(feet.above(dy)).is(PULL_UP_BARS)) {
                return true;
            }
        }
        return false;
    }

    /** The ki self-conditioning hit: a small blast on yourself, never lethal. */
    private static void selfBlast(ServerPlayer player, float charge, int result) {
        ServerLevel level = player.serverLevel();
        Vec3 chest = player.position().add(0, player.getBbHeight() * 0.6, 0);
        level.sendParticles(ParticleTypes.FLASH, chest.x, chest.y, chest.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, chest.x, chest.y, chest.z, 12 + (int) (charge * 20), 0.3, 0.4, 0.3, 0.2);
        level.playSound(null, chest.x, chest.y, chest.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.25f + charge * 0.4f, 1.6f - charge * 0.5f);
        float max = player.getMaxHealth();
        float damage = (float) (max * TrainingConfig.KI_BLAST_MAX_HEALTH_FRACTION.get() * charge * charge
                * (result == TrainingMath.MISS ? 1.0 : 0.5));
        float floor = max * 0.3f;
        damage = Math.min(damage, Math.max(0f, player.getHealth() - floor));
        if (damage > 0.01f) {
            selfInflicted = true;
            try {
                player.hurt(player.damageSources().magic(), damage);
            } finally {
                selfInflicted = false;
            }
        }
    }

    private static void feedback(ServerPlayer player, int result, double fatigue) {
        ServerLevel level = player.serverLevel();
        Vec3 p = player.position();
        if (result == TrainingMath.PERFECT) {
            level.playSound(null, p.x, p.y, p.z, SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.5f, 1.3f);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y + 1.0, p.z, 6, 0.4, 0.5, 0.4, 0.05);
        } else {
            level.playSound(null, p.x, p.y, p.z, SoundEvents.PLAYER_ATTACK_NODAMAGE, SoundSource.PLAYERS, 0.4f, 1.0f);
        }
        if (fatigue >= 60) {
            level.sendParticles(ParticleTypes.FALLING_WATER, p.x, p.y + player.getBbHeight(), p.z, 3, 0.25, 0.1, 0.25, 0);
        }
    }

    // ------------------------------------------------------------------ status

    private static void sendSession(ServerPlayer player, Session s, int kind, PhysiqueData data, EndReason reason) {
        KiPlayer ki = KiPlayer.get(player).resolve().orElse(null);
        float stamina = ki == null || ki.getMaxStamina() <= 0 ? 0f : (float) ki.getCurrentStamina() / ki.getMaxStamina();
        Net.toPlayer(player, new Packets.SessionS2C(kind, s.exercise.ordinal(), (float) s.zoneScale,
                (float) data.get(PhysiqueStat.CONDITIONING), s.reps, s.perfects, s.combo, s.growth,
                (float) data.fatigue(), stamina, reason.ordinal(), s.lastResult));
    }

    public static void sendStatus(ServerPlayer player, boolean openMenu) {
        KiPlayer ki = KiPlayer.get(player).resolve().orElse(null);
        if (ki == null) {
            return;
        }
        PhysiqueData data = PhysiqueData.get(player);
        int available = 0;
        for (Exercise e : Exercise.values()) {
            if (refusal(player, ki, e) == null) {
                available |= 1 << e.ordinal();
            }
        }
        Net.toPlayer(player, new Packets.StatusS2C(openMenu,
                (float) data.get(PhysiqueStat.MUSCLE), (float) data.get(PhysiqueStat.FAT), (float) data.get(PhysiqueStat.ENDURANCE),
                (float) data.get(PhysiqueStat.CARDIO), (float) data.get(PhysiqueStat.CONDITIONING), (float) data.fatigue(),
                data.bodyState().ordinal(), (float) gravity(player), (float) ki.totalWeightKg(),
                (float) gymFactor(player, ki, Exercise.PUSH_UPS, 1.0), available,
                player.getMainHandItem().getItem() instanceof DumbbellItem, barOverhead(player),
                ki.acceptsGrowth() ? (float) perMinuteEstimate(player, ki, Exercise.PUSH_UPS) : 0f,
                ki.acceptsGrowth() ? (float) chargePerMinute(player, ki) : 0f));
    }

    // ------------------------------------------------------------------ lifecycle

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        Session s = SESSIONS.get(player.getUUID());
        if (s == null) {
            return;
        }
        long now = player.serverLevel().getGameTime();
        if (!player.isAlive() || player.isPassenger() || player.isSpectator() || player.isSleeping()
                || player.level().dimension() != s.dimension) {
            discard(player);
            return;
        }
        if (s.hangAt != null) {
            // Holding on to the bar: no falling, kept in place (the client holds itself still too).
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0f;
            if (player.position().distanceToSqr(s.hangAt) > 0.04) {
                player.connection.teleport(s.hangAt.x, s.hangAt.y, s.hangAt.z, player.getYRot(), player.getXRot());
            }
        } else if (player.isInWater() || (now - s.startTick > 10 && !grounded(player))) {
            stop(player, EndReason.MOVED);
            return;
        }
        if (player.position().distanceToSqr(s.start) > MAX_DRIFT_SQ) {
            stop(player, EndReason.MOVED);
            return;
        }
        if (now - s.lastRepTick > IDLE_TIMEOUT_TICKS) {
            stop(player, EndReason.IDLE);
            return;
        }
        long before = s.growth;
        payOut(player, s, now);
        if (s.growth != before) {
            sendSession(player, s, 1, PhysiqueData.get(player), EndReason.STOPPED);
        }
    }

    /** Getting hit ends training (except this addon's own ki self-conditioning). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHurt(LivingHurtEvent event) {
        if (selfInflicted || event.isCanceled() || event.getAmount() <= 0f) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player && SESSIONS.containsKey(player.getUUID())) {
            stop(player, EndReason.INTERRUPTED);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player) {
            discard(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SESSIONS.remove(event.getEntity().getUUID());
        LAST_REFUSAL.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        discard(event.getEntity());
    }

    /** Someone who walks into view must learn this player's state, including "not training". */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer viewer) {
            Session s = SESSIONS.get(target.getUUID());
            int anim = s != null ? s.exercise.ordinal()
                    : com.hendrilillo.dbgtraining.mental.MentalManager.isMeditating(target)
                        ? com.hendrilillo.dbgtraining.mental.MentalManager.MEDITATION_ANIM : -1;
            Net.toPlayer(viewer, new Packets.AnimS2C(target.getUUID(), anim, 0, s == null ? 0f : s.strain));
        }
    }

    @SubscribeEvent
    public static void onServerStopping(net.minecraftforge.event.server.ServerStoppingEvent event) {
        SESSIONS.clear();
        LAST_REFUSAL.clear();
    }
}
