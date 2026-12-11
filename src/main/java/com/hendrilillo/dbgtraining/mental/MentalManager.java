package com.hendrilillo.dbgtraining.mental;

import com.blockyfy.dbgalactic.Config;
import com.blockyfy.dbgalactic.capability.KiPlayer;
import com.blockyfy.dbgalactic.combat.KnockoutManager;
import com.blockyfy.dbgalactic.common.TrainingFeedback;
import com.blockyfy.dbgalactic.common.TrainingRewards;
import com.blockyfy.dbgalactic.entity.KiWarriorEntity;
import com.blockyfy.dbgalactic.galactic.GalacticFaction;
import com.blockyfy.dbgalactic.network.DbgNetworking;
import com.hendrilillo.dbgtraining.DbgTraining;
import com.hendrilillo.dbgtraining.TrainingConfig;
import com.hendrilillo.dbgtraining.network.Net;
import com.hendrilillo.dbgtraining.network.Packets;
import com.hendrilillo.dbgtraining.physique.PhysiqueData;
import com.hendrilillo.dbgtraining.physique.PhysiqueStat;
import com.hendrilillo.dbgtraining.training.TrainingManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Mental training: the player sits down to meditate, and after a few seconds is sent into
 * the "mind void" (a flat black dimension) to fight a Dragon Block Galactic NPC of their
 * choice. Losing never kills: the blow that would have killed them sends them back to
 * where they sat down. Winning also sends them back, with the biggest growth reward of
 * any training.
 *
 * Each fight gets its own spot in the void (4096 blocks apart), the player's return point
 * is also saved on the player so a crash or logout never strands them there, and every
 * teleport happens on the server tick, never inside a damage event.
 */
@Mod.EventBusSubscriber(modid = DbgTraining.MOD_ID)
public final class MentalManager {

    public static final ResourceKey<Level> MIND_VOID =
            ResourceKey.create(Registries.DIMENSION, new ResourceLocation(DbgTraining.MOD_ID, "mind_void"));
    /** Animation id for the meditation pose (outside the Exercise range). */
    public static final int MEDITATION_ANIM = 100;

    private static final int MEDITATE_TICKS = 60;
    private static final int FIGHT_TIMEOUT_TICKS = 20 * 300;
    private static final int FLOOR_Y = 2;
    private static final int SPACING = 4096;
    private static final double START_GAP = 12.0;
    private static final double BOUND = 96.0;
    private static final String SAVE_KEY = "dbgtraining_mind_return";
    /** Marks our opponents; the "dbx_npc_service:" prefix makes the base mod skip its census for them. */
    public static final String MIND_TAG = "dbx_npc_service:dbgtraining_mind";

    /** Opponents never offered: helpers and scripted bodies that aren't real fighters. */
    private static final Set<String> EXCLUDED = Set.of("dbgalactic:master_spirit", "dbgalactic:family_npc",
            "dbgalactic:otherworld_trial",
            // Bound to their own place or event (Otherworld, World Tournament, Yardrat arena): they refuse to spawn here.
            "dbgalactic:other_world_fighter", "dbgalactic:otherworld_veteran",
            "dbgalactic:world_tournament_human", "dbgalactic:yardrat_champion");

    public enum Difficulty {
        EASY(0.75, 0.6), EVEN(1.0, 1.0), HARD(1.4, 1.6), EXTREME(2.0, 2.5), CANON(0.0, 0.0);

        final double power;
        final double reward;

        Difficulty(double power, double reward) {
            this.power = power;
            this.reward = reward;
        }

        public static Difficulty byId(int id) {
            Difficulty[] all = values();
            return id >= 0 && id < all.length ? all[id] : EVEN;
        }
    }

    public enum Outcome { WIN, LOSS, DRAW, ABORT }

    public record RosterEntry(ResourceLocation id, String nameKey, int canonPower) { }

    private enum Phase { MEDITATING, FIGHTING }

    private static final class Session {
        final UUID player;
        final ResourceLocation opponentType;
        final Difficulty difficulty;
        final Vec3 sitPos;
        final long startTick;
        Phase phase = Phase.MEDITATING;
        int slot = -1;
        int opponentId = -1;
        /**
         * Held directly: right after the teleport the void chunks aren't "visible" yet, and
         * ServerLevel.getEntity(id) only finds entities in visible chunks.
         */
        LivingEntity opponent;
        int opponentPower;
        double playerPower;
        long fightStart;
        Outcome pending;
        String failure;

        Session(UUID player, ResourceLocation opponentType, Difficulty difficulty, Vec3 sitPos, long now) {
            this.player = player;
            this.opponentType = opponentType;
            this.difficulty = difficulty;
            this.sitPos = sitPos;
            this.startTick = now;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Set<Integer> SLOTS = new TreeSet<>();
    private static List<RosterEntry> roster;
    /** Types something refused to let join the void; dropped from the list until restart. */
    private static final Set<ResourceLocation> REFUSED = new java.util.HashSet<>();

    private MentalManager() { }

    // ------------------------------------------------------------------ roster

    /** Every Dragon Block Galactic fighter NPC, found once from the entity registry. */
    public static List<RosterEntry> roster(MinecraftServer server) {
        if (roster != null) {
            return roster;
        }
        List<RosterEntry> list = new ArrayList<>();
        ServerLevel level = server.overworld();
        RandomSource rng = RandomSource.create(42L);
        for (var entry : ForgeRegistries.ENTITY_TYPES.getEntries()) {
            ResourceLocation id = entry.getKey().location();
            if (!"dbgalactic".equals(id.getNamespace()) || EXCLUDED.contains(id.toString())
                    || entry.getValue().getCategory() == net.minecraft.world.entity.MobCategory.MISC) {
                continue;
            }
            try {
                Entity e = entry.getValue().create(level);
                // Story characters (Goku, Vegeta, Piccolo, Gohan...) are unique bodies: the base mod's
                // canon cast refuses any second copy joining a level, so they can't be summoned here.
                if (e instanceof KiWarriorEntity warrior && !(e instanceof com.blockyfy.dbgalactic.galactic.canon.CanonCastBody)
                        && !REFUSED.contains(id) && !sagaGated(e)) {
                    list.add(new RosterEntry(id, entry.getValue().getDescriptionId(), Math.max(1, warrior.rollBattlePower(rng))));
                }
                if (e != null) {
                    e.discard();
                }
            } catch (Throwable t) {
                DbgTraining.LOGGER.debug("Skipping {} for mental training: {}", id, t.toString());
            }
        }
        list.sort(Comparator.comparingInt(RosterEntry::canonPower).thenComparing(r -> r.id().getPath()));
        roster = List.copyOf(list);
        return roster;
    }

    /**
     * Characters the base mod's saga directors keep unique (they cancel any body that isn't the
     * one their story tracks), plus gods, souls and fusions, left out on request. Matched by class name up the
     * hierarchy so a subclass counts too.
     */
    private static final Set<String> SAGA_GATED = Set.of("KingVegetaEntity", "AndroidSagaEntity", "BrolyEntity", "ParagusEntity",
            "BabidiEntity", "BuuEntity", "DaburaEntity", "CellSagaEntity", "CellJuniorEntity", "ColdLieutenantEntity",
            "FriezaEntity", "SorbetEntity", "FutureTrunksEntity", "GinyuForceEntity", "KingColdEntity", "BeerusEntity",
            // Deities, souls and fusions don't belong in a training rival list (on request).
            "WhisEntity", "AngelEntity", "GodOfDestructionEntity", "ShinEntity", "SupremeKaiEntity", "ElderKaiEntity",
            "HellSoulEntity", "GotenksEntity");

    private static boolean sagaGated(Entity e) {
        for (Class<?> c = e.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            if (SAGA_GATED.contains(c.getSimpleName())) {
                return true;
            }
        }
        return false;
    }

    /**
     * The player's BP on the scale NPCs use: their base battle power, without transformations
     * (the HUD's BP is this times 10). Difficulty is set against this, so "Even" means a rival
     * with exactly your BP.
     */
    public static double playerPower(KiPlayer ki) {
        double p = ki.getBattlePower();
        return Double.isFinite(p) ? Math.max(1.0, p) : 1.0;
    }

    public static boolean isBusy(Player player) {
        return SESSIONS.containsKey(player.getUUID());
    }

    public static boolean isMeditating(Player player) {
        Session s = SESSIONS.get(player.getUUID());
        return s != null && s.phase == Phase.MEDITATING;
    }

    public static boolean inMindVoid(Entity e) {
        return e.level().dimension() == MIND_VOID;
    }

    /** Why mental training can't start now, or null. */
    public static Component refusal(ServerPlayer player, KiPlayer ki) {
        if (ki == null || !ki.isCharacterCreated()) {
            return Component.translatable("refuse.dbgtraining.no_character");
        }
        if (isBusy(player) || TrainingManager.isTraining(player) || inMindVoid(player)) {
            return Component.translatable("refuse.dbgtraining.cannot_now");
        }
        if (player.isSpectator() || !player.isAlive() || player.isPassenger() || player.isSleeping() || ki.isKnockedOut()) {
            return Component.translatable("refuse.dbgtraining.cannot_now");
        }
        if (!TrainingManager.grounded(player) || player.isInWater()) {
            return Component.translatable("refuse.dbgtraining.need_ground");
        }
        if (PhysiqueData.get(player).fatigue() > 100.0 - TrainingConfig.MENTAL_FATIGUE_COST.get()) {
            return Component.translatable("refuse.dbgtraining.mental_tired");
        }
        return null;
    }

    // ------------------------------------------------------------------ start

    public static void start(ServerPlayer player, ResourceLocation type, Difficulty difficulty) {
        KiPlayer ki = KiPlayer.get(player).resolve().orElse(null);
        Component refusal = refusal(player, ki);
        boolean known = roster(player.server).stream().anyMatch(r -> r.id().equals(type));
        if (refusal == null && !known) {
            refusal = Component.translatable("refuse.dbgtraining.generic");
        }
        if (refusal == null && player.server.getLevel(MIND_VOID) == null) {
            refusal = Component.translatable("refuse.dbgtraining.mind_missing");
        }
        if (refusal != null) {
            player.displayClientMessage(refusal.copy().withStyle(ChatFormatting.RED), true);
            return;
        }
        Session s = new Session(player.getUUID(), type, difficulty, player.position(), player.serverLevel().getGameTime());
        SESSIONS.put(player.getUUID(), s);
        player.setDeltaMovement(Vec3.ZERO);
        Net.toTrackingAndSelf(player, new Packets.AnimS2C(player.getUUID(), MEDITATION_ANIM, 0, 0f));
        player.displayClientMessage(Component.translatable("msg.dbgtraining.mental.meditate").withStyle(ChatFormatting.AQUA), true);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.8f, 1.4f);
    }

    // ------------------------------------------------------------------ ticking

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || SESSIONS.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        for (Session s : new ArrayList<>(SESSIONS.values())) {
            ServerPlayer player = server.getPlayerList().getPlayer(s.player);
            if (player == null) {
                SESSIONS.remove(s.player);
                releaseSlot(s);
                continue;
            }
            if (s.phase == Phase.MEDITATING) {
                tickMeditation(player, s);
            } else {
                tickFight(server, player, s);
            }
        }
    }

    private static void tickMeditation(ServerPlayer player, Session s) {
        long now = player.serverLevel().getGameTime();
        if (!player.isAlive() || player.position().distanceToSqr(s.sitPos) > 1.0 || inMindVoid(player)) {
            cancelMeditation(player, "msg.dbgtraining.mental.broken");
            return;
        }
        ServerLevel level = player.serverLevel();
        if ((now - s.startTick) % 5 == 0) {
            level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.1, player.getZ(), 3, 0.5, 0.6, 0.5, 0.01);
        }
        if (now - s.startTick >= MEDITATE_TICKS) {
            enterVoid(player, s);
        }
    }

    private static void cancelMeditation(ServerPlayer player, String key) {
        SESSIONS.remove(player.getUUID());
        Net.toTrackingAndSelf(player, new Packets.AnimS2C(player.getUUID(), -1, 0, 0f));
        player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.YELLOW), true);
    }

    private static void enterVoid(ServerPlayer player, Session s) {
        MinecraftServer server = player.server;
        ServerLevel voidLevel = server.getLevel(MIND_VOID);
        KiPlayer ki = KiPlayer.get(player).resolve().orElse(null);
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(s.opponentType);
        if (voidLevel == null || ki == null || type == null) {
            cancelMeditation(player, "msg.dbgtraining.mental.broken");
            return;
        }
        Net.toTrackingAndSelf(player, new Packets.AnimS2C(player.getUUID(), -1, 0, 0f));

        int slot = 0;
        while (SLOTS.contains(slot)) {
            slot++;
        }
        SLOTS.add(slot);
        s.slot = slot;
        double ox = SPACING / 2.0 + slot * (double) SPACING;
        saveReturn(player, ki);

        voidLevel.getChunkAt(BlockPos.containing(ox - START_GAP, FLOOR_Y, 0));
        voidLevel.getChunkAt(BlockPos.containing(ox + START_GAP, FLOOR_Y, 0));
        player.teleportTo(voidLevel, ox - START_GAP + 0.5, FLOOR_Y, 0.5, -90f, 0f);
        if (!inMindVoid(player)) {
            DbgTraining.LOGGER.warn("Mental training: teleport of {} into the mind void was blocked (still in {})",
                    player.getGameProfile().getName(), player.level().dimension().location());
            s.failure = "teleport";
            s.pending = Outcome.ABORT;
            s.phase = Phase.FIGHTING;
            return;
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0f;
        player.setHealth(player.getMaxHealth());
        ki.setFlying(false);
        ki.setCombatMode(true);

        Entity created = type.create(voidLevel);
        if (!(created instanceof KiWarriorEntity opponent)) {
            if (created != null) {
                created.discard();
            }
            DbgTraining.LOGGER.warn("Mental training: {} is not a fighter ({})", s.opponentType, created);
            s.failure = "spawn";
            s.pending = Outcome.ABORT;
            s.phase = Phase.FIGHTING;
            return;
        }
        s.playerPower = playerPower(ki);
        int canon = Math.max(1, opponent.rollBattlePower(opponent.getRandom()));
        s.opponentPower = s.difficulty == Difficulty.CANON ? canon
                : (int) Math.max(1, Math.min(2.14e8, s.playerPower * s.difficulty.power));
        opponent.setFaction(GalacticFaction.NONE);
        opponent.setHostileToAll(true);
        opponent.setBattlePower(s.opponentPower);
        opponent.healToFull();
        opponent.moveTo(ox + START_GAP + 0.5, FLOOR_Y, 0.5, 90f, 0f);
        opponent.setPersistenceRequired();
        // A mind projection, not a real resident: keep it out of the base mod's NPC census and
        // ledger (which tracks where named characters live and may refuse or recall a body
        // that turns up somewhere else).
        opponent.addTag(MIND_TAG);
        if (!voidLevel.addFreshEntity(opponent)) {
            DbgTraining.LOGGER.warn("Mental training: spawning {} in the mind void was refused (a mod cancelled it joining the level)",
                    s.opponentType);
            REFUSED.add(s.opponentType);
            roster = null;
            s.failure = "spawn";
            s.pending = Outcome.ABORT;
            s.phase = Phase.FIGHTING;
            return;
        }
        opponent.setTarget(player);
        s.opponentId = opponent.getId();
        s.opponent = opponent;
        // Keep both fighters' chunks loaded for the whole fight.
        voidLevel.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.FORCED,
                new net.minecraft.world.level.ChunkPos(BlockPos.containing(ox, FLOOR_Y, 0)), 3,
                new net.minecraft.world.level.ChunkPos(BlockPos.containing(ox, FLOOR_Y, 0)));
        s.phase = Phase.FIGHTING;
        s.fightStart = voidLevel.getGameTime();
        DbgNetworking.syncToTracking(player);
        voidLevel.playSound(null, opponent.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 0.6f, 1.6f);
        player.displayClientMessage(Component.translatable("msg.dbgtraining.mental.enter", opponent.getName())
                .withStyle(ChatFormatting.LIGHT_PURPLE), false);
    }

    private static void tickFight(MinecraftServer server, ServerPlayer player, Session s) {
        if (s.pending != null) {
            finish(server, player, s, s.pending);
            return;
        }
        if (!inMindVoid(player)) {
            // Left by other means (a teleport ability, a command, another mod): just clean up.
            DbgTraining.LOGGER.warn("Mental training: {} left the mind void mid-fight (now in {})",
                    player.getGameProfile().getName(), player.level().dimension().location());
            s.failure = "left";
            finish(server, player, s, Outcome.ABORT);
            return;
        }
        ServerLevel level = player.serverLevel();
        Entity e = s.opponent;
        if (!(e instanceof LivingEntity opponent) || (e.isRemoved() && e.getRemovalReason() != Entity.RemovalReason.KILLED)) {
            // Gone without a fight (removed by something else): don't hand out a win for it.
            long since = level.getGameTime() - s.fightStart;
            DbgTraining.LOGGER.warn("Mental training: opponent {} vanished {} ticks into the fight (removal: {})", s.opponentType, since,
                    e == null ? "none" : e.getRemovalReason());
            s.failure = "vanished";
            finish(server, player, s, since < 100 ? Outcome.ABORT : Outcome.WIN);
            return;
        }
        if (!opponent.isAlive() || KnockoutManager.isCurrentlyKnockedOut(opponent)) {
            finish(server, player, s, Outcome.WIN);
            return;
        }
        long elapsed = level.getGameTime() - s.fightStart;
        if (elapsed >= FIGHT_TIMEOUT_TICKS) {
            finish(server, player, s, Outcome.DRAW);
            return;
        }
        double ox = SPACING / 2.0 + s.slot * (double) SPACING;
        keepInside(player, ox);
        keepInside(opponent, ox);
        if (opponent instanceof KiWarriorEntity w && w.getTarget() != player) {
            w.setTarget(player);
        }
        if (elapsed % 20 == 0) {
            long left = (FIGHT_TIMEOUT_TICKS - elapsed) / 20;
            player.displayClientMessage(Component.translatable("msg.dbgtraining.mental.timer", opponent.getName(),
                    String.format(Locale.ROOT, "%d:%02d", left / 60, left % 60)).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
    }

    /** Fell through a hole or flew off: back to the middle of this fight's spot. */
    private static void keepInside(Entity e, double ox) {
        boolean far = Math.abs(e.getX() - ox) > BOUND || Math.abs(e.getZ()) > BOUND;
        if (e.getY() < -8 || e.getY() > 200 || far) {
            e.teleportTo(ox + 0.5, FLOOR_Y, 0.5);
            e.setDeltaMovement(Vec3.ZERO);
            e.fallDistance = 0f;
        }
    }

    // ------------------------------------------------------------------ finish

    private static void finish(MinecraftServer server, ServerPlayer player, Session s, Outcome outcome) {
        SESSIONS.remove(s.player);
        ServerLevel voidLevel = server.getLevel(MIND_VOID);
        if (s.opponent != null && !s.opponent.isRemoved()) {
            s.opponent.discard();
        }
        if (voidLevel != null && s.slot >= 0) {
            double ox = SPACING / 2.0 + s.slot * (double) SPACING;
            net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(BlockPos.containing(ox, FLOOR_Y, 0));
            voidLevel.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
        }
        releaseSlot(s);
        KiPlayer ki = KiPlayer.get(player).resolve().orElse(null);
        long seconds = voidLevel != null && s.fightStart > 0 ? (voidLevel.getGameTime() - s.fightStart) / 20 : 0;
        if (inMindVoid(player)) {
            returnHome(player, ki);
        } else {
            clearReturn(player);
        }
        if (outcome == Outcome.ABORT || ki == null) {
            Component why = s.failure == null ? Component.empty()
                    : Component.literal(" (").append(Component.translatable("msg.dbgtraining.mental.why." + s.failure)).append(")");
            player.displayClientMessage(Component.translatable("msg.dbgtraining.mental.abort").append(why)
                    .withStyle(ChatFormatting.YELLOW), false);
            return;
        }
        reward(player, ki, s, outcome, seconds);
    }

    private static void reward(ServerPlayer player, KiPlayer ki, Session s, Outcome outcome, long seconds) {
        double difficulty = s.difficulty == Difficulty.CANON
                ? Math.max(0.3, Math.min(3.0, s.opponentPower / Math.max(1.0, s.playerPower)))
                : s.difficulty.reward;
        double share = switch (outcome) {
            case WIN -> 1.0;
            case LOSS -> 0.0; // losing earns nothing
            case DRAW -> TrainingConfig.MENTAL_DRAW_SHARE.get();
            default -> 0.0;
        };
        double counted = Math.max(30, Math.min(300, seconds));
        double nominal = Math.max(0.0, Config.chargeTrainingGrowthFraction()) * TrainingConfig.MENTAL_RATE.get()
                * counted * difficulty * share * TrainingConfig.GLOBAL_GROWTH_MULTIPLIER.get();
        long applied = 0;
        if (nominal > 0) {
            if (ki.usesBasePowerProgression()) {
                if (ki.acceptsGrowth()) {
                    applied = TrainingRewards.grantGrowth(ki, nominal, true);
                    TrainingFeedback.creditGrowth(player, applied, false);
                }
            } else {
                int tp = ki.addTrainingPoints(Math.max(1, TrainingRewards.timeChannelFloor(ki.getStatUpCost(), nominal)));
                TrainingFeedback.credit(player, tp, false);
            }
        }
        PhysiqueData data = PhysiqueData.get(player);
        data.setFatigue(data.fatigue() + TrainingConfig.MENTAL_FATIGUE_COST.get() * (outcome == Outcome.WIN ? 0.7 : 1.0));
        if (outcome == Outcome.WIN) {
            data.add(PhysiqueStat.CONDITIONING, 6.0 * difficulty);
            data.add(PhysiqueStat.ENDURANCE, 4.0 * difficulty);
        }
        data.save(player);
        String key = switch (outcome) {
            case WIN -> "msg.dbgtraining.mental.win";
            case LOSS -> "msg.dbgtraining.mental.loss";
            default -> "msg.dbgtraining.mental.draw";
        };
        ChatFormatting color = outcome == Outcome.WIN ? ChatFormatting.GOLD : outcome == Outcome.LOSS ? ChatFormatting.RED : ChatFormatting.YELLOW;
        Component msg = outcome == Outcome.LOSS ? Component.translatable(key)
                : Component.translatable(key, TrainingRewards.formatGrowth(applied));
        player.displayClientMessage(msg.copy().withStyle(color), false);
        player.serverLevel().playSound(null, player.blockPosition(),
                outcome == Outcome.WIN ? SoundEvents.PLAYER_LEVELUP : SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.8f, 1.0f);
    }

    private static void releaseSlot(Session s) {
        if (s.slot >= 0) {
            SLOTS.remove(s.slot);
            s.slot = -1;
        }
    }

    // ------------------------------------------------------------------ return point

    private static void saveReturn(ServerPlayer player, KiPlayer ki) {
        CompoundTag tag = new CompoundTag();
        tag.putString("dim", player.level().dimension().location().toString());
        tag.putDouble("x", player.getX());
        tag.putDouble("y", player.getY());
        tag.putDouble("z", player.getZ());
        tag.putFloat("yaw", player.getYRot());
        tag.putFloat("pitch", player.getXRot());
        tag.putFloat("health", player.getHealth());
        tag.putBoolean("flying", ki.isFlying());
        persisted(player).put(SAVE_KEY, tag);
    }

    private static void clearReturn(ServerPlayer player) {
        persisted(player).remove(SAVE_KEY);
    }

    private static CompoundTag persisted(ServerPlayer player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) {
            root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }

    /** Back to where the player sat down, with the health they had then (the fight was in their mind). */
    private static void returnHome(ServerPlayer player, KiPlayer ki) {
        CompoundTag tag = persisted(player).getCompound(SAVE_KEY);
        MinecraftServer server = player.server;
        ServerLevel back = null;
        if (tag.contains("dim")) {
            ResourceLocation dim = ResourceLocation.tryParse(tag.getString("dim"));
            if (dim != null) {
                back = server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
            }
        }
        if (back == null || back.dimension() == MIND_VOID) {
            back = server.overworld();
            BlockPos spawn = back.getSharedSpawnPos();
            player.teleportTo(back, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, player.getYRot(), 0f);
        } else {
            player.teleportTo(back, tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"), tag.getFloat("yaw"), tag.getFloat("pitch"));
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0f;
        if (tag.contains("health")) {
            player.setHealth(Math.max(1f, Math.min(player.getMaxHealth(), tag.getFloat("health"))));
        }
        if (ki != null) {
            if (ki.isKnockedOut()) {
                KnockoutManager.comeTo(player);
            }
            ki.setFlying(tag.getBoolean("flying"));
            DbgNetworking.syncToTracking(player);
        }
        clearReturn(player);
        player.serverLevel().sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1, player.getZ(), 20, 0.4, 0.8, 0.4, 0.05);
    }

    // ------------------------------------------------------------------ events

    private static Session fightOf(Entity e) {
        for (Session s : SESSIONS.values()) {
            if (s.phase == Phase.FIGHTING && (s.player.equals(e.getUUID()) || s.opponentId == e.getId())) {
                return s;
            }
        }
        return null;
    }

    /** The blow that would end either fighter ends the fight instead (resolved next tick). */
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onLethal(LivingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !inMindVoid(victim)) {
            return;
        }
        Session s = fightOf(victim);
        if (s == null || s.pending != null || event.getAmount() < victim.getHealth()) {
            return;
        }
        s.pending = victim.getUUID().equals(s.player) ? Outcome.LOSS : Outcome.WIN;
        event.setCanceled(true);
    }

    /** Meditation is broken by any hit. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHurt(LivingHurtEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || !isMeditating(player)) {
            return;
        }
        cancelMeditation(player, "msg.dbgtraining.mental.broken");
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide) {
            return;
        }
        Session s = SESSIONS.get(dead.getUUID());
        if (s != null && s.phase == Phase.MEDITATING && dead instanceof ServerPlayer sp) {
            SESSIONS.remove(dead.getUUID());
            Net.toTrackingAndSelf(sp, new Packets.AnimS2C(sp.getUUID(), -1, 0, 0f));
            return;
        }
        Session fight = fightOf(dead);
        if (fight != null && fight.pending == null) {
            if (dead.getUUID().equals(fight.player)) {
                // Something got past the lethal-blow guard: never die in your own mind.
                event.setCanceled(true);
                dead.setHealth(1f);
                fight.pending = Outcome.LOSS;
            } else {
                fight.pending = Outcome.WIN;
            }
        }
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (inMindVoid(event.getEntity()) && !(event.getEntity() instanceof Player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onXp(LivingExperienceDropEvent event) {
        if (inMindVoid(event.getEntity()) && !(event.getEntity() instanceof Player)) {
            event.setCanceled(true);
        }
    }

    /** The void floor can't be broken or built on (creative players excepted). */
    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() != null && !event.getPlayer().isCreative() && inMindVoid(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof Player p && !p.isCreative() && inMindVoid(p)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel().dimension() == MIND_VOID) {
            event.getAffectedBlocks().clear();
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Session s = SESSIONS.get(player.getUUID());
        if (s != null) {
            finish(player.server, player, s, Outcome.ABORT);
        }
    }

    /** Logged in inside the void without a fight (crash, old save): send them back. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && inMindVoid(player) && !isBusy(player)) {
            returnHome(player, KiPlayer.get(player).resolve().orElse(null));
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Session s = SESSIONS.remove(player.getUUID());
            if (s != null) {
                releaseSlot(s);
            }
            if (inMindVoid(player)) {
                returnHome(player, KiPlayer.get(player).resolve().orElse(null));
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        // No teleporting while the server shuts down: the opponent goes, and the saved return
        // point sends the player home when they next log in.
        ServerLevel voidLevel = event.getServer().getLevel(MIND_VOID);
        for (Session s : SESSIONS.values()) {
            Entity e = s.opponent;
            if (e != null) {
                e.discard();
            }
        }
        SESSIONS.clear();
        SLOTS.clear();
        roster = null;
    }
}
