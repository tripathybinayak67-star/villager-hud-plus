package dev.villagerhudplus.net;

import dev.villagerhudplus.VillagerHudPlus;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BulkTradePayload(int containerId, int offerIndex) implements CustomPacketPayload {
    public static final Type<BulkTradePayload> TYPE =
            new Type<>(VillagerHudPlus.id("bulk_trade"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BulkTradePayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, BulkTradePayload::containerId,
                    ByteBufCodecs.VAR_INT, BulkTradePayload::offerIndex,
                    BulkTradePayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
