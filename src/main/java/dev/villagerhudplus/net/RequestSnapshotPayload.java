package dev.villagerhudplus.net;

import dev.villagerhudplus.VillagerHudPlus;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RequestSnapshotPayload(int entityId) implements CustomPacketPayload {
    public static final Type<RequestSnapshotPayload> TYPE =
            new Type<>(VillagerHudPlus.id("request_snapshot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RequestSnapshotPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, RequestSnapshotPayload::entityId,
                    RequestSnapshotPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
