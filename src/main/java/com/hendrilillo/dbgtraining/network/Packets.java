package com.hendrilillo.dbgtraining.network;

import com.hendrilillo.dbgtraining.client.ClientHooks;
import com.hendrilillo.dbgtraining.mental.MentalManager;
import com.hendrilillo.dbgtraining.training.TrainingManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** Every packet of the addon. Client-side handling is routed through ClientHooks. */
public final class Packets {

    private Packets() { }

    // ---------------------------------------------------------------- client -> server

    /** Ask for a fresh status snapshot and open the training menu. */
    public record OpenMenuC2S() {
        public static void encode(OpenMenuC2S m, FriendlyByteBuf b) { }
        public static OpenMenuC2S decode(FriendlyByteBuf b) { return new OpenMenuC2S(); }
        public static void handle(OpenMenuC2S m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) {
                    TrainingManager.sendStatus(p, true);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public record StartExerciseC2S(int exercise) {
        public static void encode(StartExerciseC2S m, FriendlyByteBuf b) { b.writeVarInt(m.exercise); }
        public static StartExerciseC2S decode(FriendlyByteBuf b) { return new StartExerciseC2S(b.readVarInt()); }
        public static void handle(StartExerciseC2S m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) {
                    TrainingManager.start(p, m.exercise);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }

    /** One rep's result as judged by the client minigame (0 miss, 1 good, 2 perfect) plus a charge value. */
    public record RepC2S(int result, float value) {
        public static void encode(RepC2S m, FriendlyByteBuf b) { b.writeByte(m.result); b.writeFloat(m.value); }
        public static RepC2S decode(FriendlyByteBuf b) { return new RepC2S(b.readByte(), b.readFloat()); }
        public static void handle(RepC2S m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) {
                    TrainingManager.rep(p, m.result, m.value);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public record StopExerciseC2S() {
        public static void encode(StopExerciseC2S m, FriendlyByteBuf b) { }
        public static StopExerciseC2S decode(FriendlyByteBuf b) { return new StopExerciseC2S(); }
        public static void handle(StopExerciseC2S m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) {
                    TrainingManager.stop(p, TrainingManager.EndReason.STOPPED);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }

    // ---------------------------------------------------------------- server -> client

    /**
     * Status for the training menu. Physique values are 0-1000, fatigue 0-100.
     * available: one bit per Exercise ordinal; blocked reasons are explained in the menu.
     */
    public record StatusS2C(boolean openMenu, float muscle, float fat, float endurance, float cardio, float conditioning,
                            float fatigue, int bodyState, float gravity, float kilograms, float gymFactor,
                            int available, boolean holdingDumbbell, boolean barOverhead,
                            float perMinute, float chargePerMinute) {
        public static void encode(StatusS2C m, FriendlyByteBuf b) {
            b.writeBoolean(m.openMenu);
            b.writeFloat(m.muscle); b.writeFloat(m.fat); b.writeFloat(m.endurance);
            b.writeFloat(m.cardio); b.writeFloat(m.conditioning); b.writeFloat(m.fatigue);
            b.writeVarInt(m.bodyState);
            b.writeFloat(m.gravity); b.writeFloat(m.kilograms); b.writeFloat(m.gymFactor);
            b.writeVarInt(m.available);
            b.writeBoolean(m.holdingDumbbell); b.writeBoolean(m.barOverhead);
            b.writeFloat(m.perMinute); b.writeFloat(m.chargePerMinute);
        }
        public static StatusS2C decode(FriendlyByteBuf b) {
            return new StatusS2C(b.readBoolean(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(),
                    b.readFloat(), b.readVarInt(), b.readFloat(), b.readFloat(), b.readFloat(), b.readVarInt(),
                    b.readBoolean(), b.readBoolean(), b.readFloat(), b.readFloat());
        }
        public static void handle(StatusS2C m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.onStatus(m)));
            ctx.get().setPacketHandled(true);
        }
    }

    /**
     * The owner's own session. kind: 0 start, 1 update, 2 end.
     * growth is the session's total base-power growth in the base mod's units (1,000,000 = 1 power).
     */
    public record SessionS2C(int kind, int exercise, float zoneScale, float conditioning, int reps, int perfects,
                             int combo, long growth, float fatigue, float staminaFraction, int endReason, int lastResult) {
        public static void encode(SessionS2C m, FriendlyByteBuf b) {
            b.writeByte(m.kind); b.writeVarInt(m.exercise); b.writeFloat(m.zoneScale); b.writeFloat(m.conditioning);
            b.writeVarInt(m.reps); b.writeVarInt(m.perfects); b.writeVarInt(m.combo); b.writeVarLong(m.growth);
            b.writeFloat(m.fatigue); b.writeFloat(m.staminaFraction); b.writeVarInt(m.endReason); b.writeByte(m.lastResult);
        }
        public static SessionS2C decode(FriendlyByteBuf b) {
            return new SessionS2C(b.readByte(), b.readVarInt(), b.readFloat(), b.readFloat(), b.readVarInt(), b.readVarInt(),
                    b.readVarInt(), b.readVarLong(), b.readFloat(), b.readFloat(), b.readVarInt(), b.readByte());
        }
        public static void handle(SessionS2C m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.onSession(m)));
            ctx.get().setPacketHandled(true);
        }
    }

    /**
     * Animation state of any training player, for everyone who can see them.
     * exercise -1 = not training. event: 0 none, 1 successful rep, 2 failed rep.
     * strain 0..1 drives trembling (felt gravity + weight).
     */
    public record AnimS2C(UUID player, int exercise, int event, float strain) {
        public static void encode(AnimS2C m, FriendlyByteBuf b) {
            b.writeUUID(m.player); b.writeVarInt(m.exercise + 1); b.writeByte(m.event); b.writeFloat(m.strain);
        }
        public static AnimS2C decode(FriendlyByteBuf b) {
            return new AnimS2C(b.readUUID(), b.readVarInt() - 1, b.readByte(), b.readFloat());
        }
        public static void handle(AnimS2C m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.onAnim(m)));
            ctx.get().setPacketHandled(true);
        }
    }

    // ------------------------------------------------------------------ mental training

    /** Ask for the opponent list (opens the selection screen). */
    public record OpenMentalC2S() {
        public static void encode(OpenMentalC2S m, FriendlyByteBuf b) { }
        public static OpenMentalC2S decode(FriendlyByteBuf b) { return new OpenMentalC2S(); }
        public static void handle(OpenMentalC2S m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) {
                    sendMentalRoster(p);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Sends the opponent list, which opens the mental training screen. */
    public static void sendMentalRoster(ServerPlayer p) {
        {
            {
                var ki = com.blockyfy.dbgalactic.capability.KiPlayer.get(p).resolve().orElse(null);
                List<RosterEntry> list = new ArrayList<>();
                for (MentalManager.RosterEntry r : MentalManager.roster(p.server)) {
                    list.add(new RosterEntry(r.id().toString(), r.nameKey(), r.canonPower()));
                }
                Component refusal = MentalManager.refusal(p, ki);
                Net.toPlayer(p, new MentalRosterS2C(list, ki == null ? 1.0 : MentalManager.playerPower(ki),
                        refusal == null ? "" : Component.Serializer.toJson(refusal)));
            }
        }
    }

    public record RosterEntry(String id, String nameKey, int canonPower) { }

    public record MentalRosterS2C(List<RosterEntry> entries, double playerPower, String refusalJson) {
        public static void encode(MentalRosterS2C m, FriendlyByteBuf b) {
            b.writeVarInt(m.entries.size());
            for (RosterEntry e : m.entries) {
                b.writeUtf(e.id); b.writeUtf(e.nameKey); b.writeVarInt(e.canonPower);
            }
            b.writeDouble(m.playerPower);
            b.writeUtf(m.refusalJson);
        }
        public static MentalRosterS2C decode(FriendlyByteBuf b) {
            int n = Math.min(512, b.readVarInt());
            List<RosterEntry> list = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                list.add(new RosterEntry(b.readUtf(256), b.readUtf(256), b.readVarInt()));
            }
            return new MentalRosterS2C(list, b.readDouble(), b.readUtf(4096));
        }
        public static void handle(MentalRosterS2C m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.onMentalRoster(m)));
            ctx.get().setPacketHandled(true);
        }
    }

    public record StartMentalC2S(String opponent, int difficulty) {
        public static void encode(StartMentalC2S m, FriendlyByteBuf b) {
            b.writeUtf(m.opponent); b.writeVarInt(m.difficulty);
        }
        public static StartMentalC2S decode(FriendlyByteBuf b) {
            return new StartMentalC2S(b.readUtf(256), b.readVarInt());
        }
        public static void handle(StartMentalC2S m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                ResourceLocation id = ResourceLocation.tryParse(m.opponent);
                if (p != null && id != null) {
                    MentalManager.start(p, id, MentalManager.Difficulty.byId(m.difficulty));
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }
}
