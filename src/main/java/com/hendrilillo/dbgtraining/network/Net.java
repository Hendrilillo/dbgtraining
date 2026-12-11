package com.hendrilillo.dbgtraining.network;

import com.hendrilillo.dbgtraining.DbgTraining;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

public final class Net {

    private static final String VERSION = "2";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(DbgTraining.MOD_ID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private Net() { }

    public static void register() {
        int id = 0;
        CHANNEL.registerMessage(id++, Packets.OpenMenuC2S.class, Packets.OpenMenuC2S::encode, Packets.OpenMenuC2S::decode,
                Packets.OpenMenuC2S::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, Packets.StartExerciseC2S.class, Packets.StartExerciseC2S::encode, Packets.StartExerciseC2S::decode,
                Packets.StartExerciseC2S::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, Packets.RepC2S.class, Packets.RepC2S::encode, Packets.RepC2S::decode,
                Packets.RepC2S::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, Packets.StopExerciseC2S.class, Packets.StopExerciseC2S::encode, Packets.StopExerciseC2S::decode,
                Packets.StopExerciseC2S::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, Packets.StatusS2C.class, Packets.StatusS2C::encode, Packets.StatusS2C::decode,
                Packets.StatusS2C::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, Packets.SessionS2C.class, Packets.SessionS2C::encode, Packets.SessionS2C::decode,
                Packets.SessionS2C::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, Packets.AnimS2C.class, Packets.AnimS2C::encode, Packets.AnimS2C::decode,
                Packets.AnimS2C::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, Packets.OpenMentalC2S.class, Packets.OpenMentalC2S::encode, Packets.OpenMentalC2S::decode,
                Packets.OpenMentalC2S::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, Packets.MentalRosterS2C.class, Packets.MentalRosterS2C::encode, Packets.MentalRosterS2C::decode,
                Packets.MentalRosterS2C::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, Packets.StartMentalC2S.class, Packets.StartMentalC2S::encode, Packets.StartMentalC2S::decode,
                Packets.StartMentalC2S::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    public static void toPlayer(ServerPlayer player, Object msg) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
    }

    /** To the player and everyone who can currently see them. */
    public static void toTrackingAndSelf(ServerPlayer player, Object msg) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), msg);
    }
}
