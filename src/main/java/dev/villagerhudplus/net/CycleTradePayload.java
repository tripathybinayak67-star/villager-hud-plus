package dev.villagerhudplus.net;

import dev.villagerhudplus.VillagerHudPlus;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record CycleTradePayload(int containerId) implements CustomPacketPayload {
    public static final Type<CycleTradePayload> TYPE =
            new Type<>(VillagerHudPlus.id("cycle_trade"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CycleTradePayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, CycleTradePayload::containerId,
                    CycleTradePayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
