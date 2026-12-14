package dev.villagerhudplus.net;

import dev.villagerhudplus.VillagerHudPlus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public record VillagerSnapshotPayload(
        int entityId,
        byte kind,
        String professionKey,
        String biomeKey,
        int level,
        int xp,
        int reputation,
        int majorPositive,
        int minorPositive,
        int tradingGossip,
        int negativeGossip,
        int restocksToday,
        int restockCooldownTicks,
        boolean workingHours,
        Optional<BlockPos> jobPos,
        Optional<BlockPos> bedPos,
        int foodPoints,
        boolean canBreed,
        boolean sleptRecently,
        boolean threatNearby,
        int conversionTicks,
        int despawnTicks,
        MerchantOffers unlockedOffers,
        List<LockedTierOffer> lockedOffers
) implements CustomPacketPayload {

    public static final byte KIND_VILLAGER = 0;
    public static final byte KIND_WANDERING_TRADER = 1;
    public static final byte KIND_ZOMBIE_VILLAGER = 2;

    public static final Type<VillagerSnapshotPayload> TYPE =
            new Type<>(VillagerHudPlus.id("villager_snapshot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, VillagerSnapshotPayload> CODEC =
            StreamCodec.of(VillagerSnapshotPayload::encode, VillagerSnapshotPayload::decode);

    public record LockedTierOffer(int tier, MerchantOffer offer) {}

    private static void encode(RegistryFriendlyByteBuf buf, VillagerSnapshotPayload p) {
        buf.writeVarInt(p.entityId);
        buf.writeByte(p.kind);
        buf.writeUtf(p.professionKey);
        buf.writeUtf(p.biomeKey);
        buf.writeVarInt(p.level);
        buf.writeVarInt(p.xp);
        buf.writeVarInt(p.reputation);
        buf.writeVarInt(p.majorPositive);
        buf.writeVarInt(p.minorPositive);
        buf.writeVarInt(p.tradingGossip);
        buf.writeVarInt(p.negativeGossip);
        buf.writeVarInt(p.restocksToday);
        buf.writeVarInt(p.restockCooldownTicks);
        buf.writeBoolean(p.workingHours);

        buf.writeBoolean(p.jobPos.isPresent());
        p.jobPos.ifPresent(buf::writeBlockPos);
        buf.writeBoolean(p.bedPos.isPresent());
        p.bedPos.ifPresent(buf::writeBlockPos);

        buf.writeVarInt(p.foodPoints);
        buf.writeBoolean(p.canBreed);
        buf.writeBoolean(p.sleptRecently);
        buf.writeBoolean(p.threatNearby);
        buf.writeVarInt(p.conversionTicks);
        buf.writeVarInt(p.despawnTicks);

        MerchantOffers.STREAM_CODEC.encode(buf, p.unlockedOffers);

        buf.writeVarInt(p.lockedOffers.size());
        for (LockedTierOffer lo : p.lockedOffers) {
            buf.writeVarInt(lo.tier());
            MerchantOffer.STREAM_CODEC.encode(buf, lo.offer());
        }
    }

    private static VillagerSnapshotPayload decode(RegistryFriendlyByteBuf buf) {
        int entityId = buf.readVarInt();
        byte kind = buf.readByte();
        String professionKey = buf.readUtf();
        String biomeKey = buf.readUtf();
        int level = buf.readVarInt();
        int xp = buf.readVarInt();
        int reputation = buf.readVarInt();
        int majorPositive = buf.readVarInt();
        int minorPositive = buf.readVarInt();
        int tradingGossip = buf.readVarInt();
        int negativeGossip = buf.readVarInt();
        int restocksToday = buf.readVarInt();
        int restockCooldownTicks = buf.readVarInt();
        boolean workingHours = buf.readBoolean();

        Optional<BlockPos> jobPos = buf.readBoolean() ? Optional.of(buf.readBlockPos()) : Optional.empty();
        Optional<BlockPos> bedPos = buf.readBoolean() ? Optional.of(buf.readBlockPos()) : Optional.empty();

        int foodPoints = buf.readVarInt();
        boolean canBreed = buf.readBoolean();
        boolean sleptRecently = buf.readBoolean();
        boolean threatNearby = buf.readBoolean();
        int conversionTicks = buf.readVarInt();
        int despawnTicks = buf.readVarInt();

        MerchantOffers unlocked = MerchantOffers.STREAM_CODEC.decode(buf);

        int lockedCount = buf.readVarInt();
        List<LockedTierOffer> locked = new ArrayList<>(lockedCount);
        for (int i = 0; i < lockedCount; i++) {
            int tier = buf.readVarInt();
            MerchantOffer offer = MerchantOffer.STREAM_CODEC.decode(buf);
            locked.add(new LockedTierOffer(tier, offer));
        }

        return new VillagerSnapshotPayload(
                entityId, kind, professionKey, biomeKey, level, xp,
                reputation, majorPositive, minorPositive, tradingGossip, negativeGossip,
                restocksToday, restockCooldownTicks, workingHours,
                jobPos, bedPos, foodPoints, canBreed, sleptRecently, threatNearby,
                conversionTicks, despawnTicks, unlocked, locked
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
