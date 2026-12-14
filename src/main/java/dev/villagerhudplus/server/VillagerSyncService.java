package dev.villagerhudplus.server;

import dev.villagerhudplus.mixin.AbstractVillagerAccessor;
import dev.villagerhudplus.mixin.MerchantMenuAccessor;
import dev.villagerhudplus.mixin.VillagerAccessor;
import dev.villagerhudplus.mixin.ZombieVillagerAccessor;
import dev.villagerhudplus.net.BulkTradePayload;
import dev.villagerhudplus.net.CycleTradePayload;
import dev.villagerhudplus.net.RequestSnapshotPayload;
import dev.villagerhudplus.net.VillagerSnapshotPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.gossip.GossipContainer;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.item.trading.TradeSet;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class VillagerSyncService {
    private static final double MAX_INSPECT_DIST_SQ = 48.0 * 48.0;

    private VillagerSyncService() {}

    public static void handleSnapshotRequest(RequestSnapshotPayload payload, ServerPlayNetworking.Context ctx) {
        ServerPlayer player = ctx.player();
        ctx.server().execute(() -> {
            ServerLevel level = player.level();
            Entity entity = level.getEntity(payload.entityId());
            if (entity == null || entity.distanceToSqr(player) > MAX_INSPECT_DIST_SQ) {
                return;
            }
            VillagerSnapshotPayload snap = buildSnapshot(level, player, entity);
            if (snap != null) {
                ServerPlayNetworking.send(player, snap);
            }
        });
    }

    public static void handleCycleTrade(CycleTradePayload payload, ServerPlayNetworking.Context ctx) {
        ServerPlayer player = ctx.player();
        ctx.server().execute(() -> {
            if (!(player.containerMenu instanceof MerchantMenu menu) || menu.containerId != payload.containerId()) {
                return;
            }
            Merchant trader = ((MerchantMenuAccessor) menu).vhp$getTrader();
            if (!(trader instanceof Villager villager)) {
                return;
            }
            if (villager.getVillagerXp() > 0) {
                return;
            }
            VillagerData data = villager.getVillagerData();
            if (data.profession().is(VillagerProfession.NONE) || data.profession().is(VillagerProfession.NITWIT)) {
                return;
            }

            ServerLevel level = player.level();
            AbstractVillagerAccessor abs = (AbstractVillagerAccessor) villager;
            VillagerAccessor vac = (VillagerAccessor) villager;

            abs.vhp$setOffers(new MerchantOffers());
            abs.vhp$invokeUpdateTrades(level);
            vac.vhp$invokeResetSpecialPrices();
            vac.vhp$invokeUpdateSpecialPrices(player);

            player.sendMerchantOffers(
                    menu.containerId,
                    villager.getOffers(),
                    data.level(),
                    villager.getVillagerXp(),
                    villager.showProgressBar(),
                    villager.canRestock()
            );

            VillagerSnapshotPayload snap = buildSnapshot(level, player, villager);
            if (snap != null) {
                ServerPlayNetworking.send(player, snap);
            }
        });
    }

    public static void handleBulkTrade(BulkTradePayload payload, ServerPlayNetworking.Context ctx) {
        ServerPlayer player = ctx.player();
        ctx.server().execute(() -> {
            if (!(player.containerMenu instanceof MerchantMenu menu) || menu.containerId != payload.containerId()) {
                return;
            }
            Merchant trader = ((MerchantMenuAccessor) menu).vhp$getTrader();
            if (trader == null) {
                return;
            }
            MerchantOffers offers = trader.getOffers();
            if (payload.offerIndex() < 0 || payload.offerIndex() >= offers.size()) {
                return;
            }
            MerchantOffer offer = offers.get(payload.offerIndex());
            Inventory inv = player.getInventory();
            int completed = 0;

            while (!offer.isOutOfStock() && completed < 64) {
                ItemStack costA = offer.getCostA();
                ItemStack costB = offer.getCostB();
                if (!hasItems(inv, costA, costB)) {
                    break;
                }
                consumeItem(inv, costA);
                if (!costB.isEmpty()) {
                    consumeItem(inv, costB);
                }
                ItemStack result = offer.assemble();
                if (!inv.add(result)) {
                    player.spawnAtLocation(player.level(), result);
                }
                trader.notifyTrade(offer);
                completed++;
            }

            if (completed > 0) {
                inv.setChanged();
                int lvl = trader instanceof Villager v ? v.getVillagerData().level() : 1;
                player.sendMerchantOffers(
                        menu.containerId,
                        trader.getOffers(),
                        lvl,
                        trader.getVillagerXp(),
                        trader.showProgressBar(),
                        trader.canRestock()
                );
                if (trader instanceof Entity e) {
                    VillagerSnapshotPayload snap = buildSnapshot(player.level(), player, e);
                    if (snap != null) {
                        ServerPlayNetworking.send(player, snap);
                    }
                }
            }
        });
    }

    public static VillagerSnapshotPayload buildSnapshot(ServerLevel level, ServerPlayer player, Entity entity) {
        if (entity instanceof Villager villager) {
            return buildVillagerSnapshot(level, player, villager);
        }
        if (entity instanceof WanderingTrader trader) {
            return buildTraderSnapshot(trader);
        }
        if (entity instanceof ZombieVillager zv) {
            return buildZombieSnapshot(zv);
        }
        return null;
    }

    private static VillagerSnapshotPayload buildVillagerSnapshot(ServerLevel level, ServerPlayer player, Villager villager) {
        VillagerData data = villager.getVillagerData();
        VillagerAccessor vac = (VillagerAccessor) villager;

        String profKey = data.profession().unwrapKey()
                .map(k -> k.identifier().getPath())
                .orElse("none");
        String biomeKey = data.type().unwrapKey()
                .map(k -> k.identifier().getPath())
                .orElse("plains");

        UUID pid = player.getUUID();
        GossipContainer gossips = villager.getGossips();
        int rep = villager.getPlayerReputation(player);
        int majorPos = gossips.getReputation(pid, t -> t == GossipType.MAJOR_POSITIVE);
        int minorPos = gossips.getReputation(pid, t -> t == GossipType.MINOR_POSITIVE);
        int tradingGossip = gossips.getReputation(pid, t -> t == GossipType.TRADING);
        int negGossip = gossips.getReputation(pid, t -> t == GossipType.MINOR_NEGATIVE || t == GossipType.MAJOR_NEGATIVE);

        long now = level.getGameTime();
        long dayTime = level.getDefaultClockTime() % 24000L;
        boolean workingHours = dayTime >= 2000L && dayTime < 9000L;
        long sinceRestock = Math.max(0L, now - vac.vhp$getLastRestockGameTime());
        int restockCooldown = (int) Math.max(0L, 2400L - sinceRestock);

        Optional<BlockPos> jobPos = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).map(GlobalPos::pos);
        Optional<BlockPos> bedPos = villager.getBrain().getMemory(MemoryModuleType.HOME).map(GlobalPos::pos);

        int foodPoints = vac.vhp$getFoodLevel() + vac.vhp$invokeCountFoodPointsInInventory();
        boolean canBreed = villager.canBreed();

        boolean sleptRecently = villager.getBrain().getMemory(MemoryModuleType.LAST_SLEPT)
                .map(last -> (now - last) < 24000L)
                .orElse(false);

        AABB threatBox = villager.getBoundingBox().inflate(10.0);
        boolean threatNearby = !level.getEntitiesOfClass(Entity.class, threatBox, e -> e instanceof Enemy && e.isAlive()).isEmpty();

        MerchantOffers unlocked = new MerchantOffers();
        for (MerchantOffer o : villager.getOffers()) {
            unlocked.add(o.copy());
        }

        List<VillagerSnapshotPayload.LockedTierOffer> locked = collectLockedPreview(level, villager, data);

        return new VillagerSnapshotPayload(
                villager.getId(),
                VillagerSnapshotPayload.KIND_VILLAGER,
                profKey,
                biomeKey,
                data.level(),
                villager.getVillagerXp(),
                rep,
                majorPos,
                minorPos,
                tradingGossip,
                negGossip,
                vac.vhp$getNumberOfRestocksToday(),
                restockCooldown,
                workingHours,
                jobPos,
                bedPos,
                foodPoints,
                canBreed,
                sleptRecently,
                threatNearby,
                0,
                0,
                unlocked,
                locked
        );
    }

    private static List<VillagerSnapshotPayload.LockedTierOffer> collectLockedPreview(
            ServerLevel level, Villager villager, VillagerData data) {
        List<VillagerSnapshotPayload.LockedTierOffer> out = new ArrayList<>();
        Holder<VillagerProfession> prof = data.profession();
        if (prof.is(VillagerProfession.NONE) || prof.is(VillagerProfession.NITWIT)) {
            return out;
        }
        AbstractVillagerAccessor abs = (AbstractVillagerAccessor) villager;
        int startTier = Math.max(1, data.level() + 1);
        for (int tier = startTier; tier <= VillagerData.MAX_VILLAGER_LEVEL; tier++) {
            ResourceKey<TradeSet> tradeSetKey = prof.value().getTrades(tier);
            if (tradeSetKey == null) {
                continue;
            }
            MerchantOffers temp = new MerchantOffers();
            try {
                abs.vhp$invokeAddOffersFromTradeSet(level, temp, tradeSetKey);
            } catch (Exception ignored) {
            }
            for (MerchantOffer offer : temp) {
                out.add(new VillagerSnapshotPayload.LockedTierOffer(tier, offer));
            }
        }
        return out;
    }

    private static VillagerSnapshotPayload buildTraderSnapshot(WanderingTrader trader) {
        MerchantOffers offers = new MerchantOffers();
        for (MerchantOffer o : trader.getOffers()) {
            offers.add(o.copy());
        }
        return new VillagerSnapshotPayload(
                trader.getId(),
                VillagerSnapshotPayload.KIND_WANDERING_TRADER,
                "wandering_trader",
                "wandering",
                1, 0,
                0, 0, 0, 0, 0,
                0, 0, true,
                Optional.empty(), Optional.empty(),
                0, false, false, false,
                0, trader.getDespawnDelay(),
                offers,
                List.of()
        );
    }

    private static VillagerSnapshotPayload buildZombieSnapshot(ZombieVillager zv) {
        VillagerData data = zv.getVillagerData();
        String profKey = data.profession().unwrapKey()
                .map(k -> k.identifier().getPath())
                .orElse("none");
        String biomeKey = data.type().unwrapKey()
                .map(k -> k.identifier().getPath())
                .orElse("plains");
        int convTicks = zv.isConverting() ? Math.max(0, ((ZombieVillagerAccessor) zv).vhp$getConversionTime()) : 0;

        return new VillagerSnapshotPayload(
                zv.getId(),
                VillagerSnapshotPayload.KIND_ZOMBIE_VILLAGER,
                profKey,
                biomeKey,
                data.level(),
                0,
                0, 0, 0, 0, 0,
                0, 0, false,
                Optional.empty(), Optional.empty(),
                0, false, false, false,
                convTicks, 0,
                new MerchantOffers(),
                List.of()
        );
    }

    private static boolean hasItems(Inventory inv, ItemStack costA, ItemStack costB) {
        if (costA.isEmpty()) {
            return false;
        }
        boolean sameItem = !costB.isEmpty() && ItemStack.isSameItemSameComponents(costA, costB);
        if (sameItem) {
            return countMatching(inv, costA) >= (costA.getCount() + costB.getCount());
        }
        if (countMatching(inv, costA) < costA.getCount()) {
            return false;
        }
        return costB.isEmpty() || countMatching(inv, costB) >= costB.getCount();
    }

    private static int countMatching(Inventory inv, ItemStack target) {
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && ItemStack.isSameItemSameComponents(s, target)) {
                total += s.getCount();
            }
        }
        return total;
    }

    private static void consumeItem(Inventory inv, ItemStack target) {
        int rem = target.getCount();
        for (int i = 0; i < inv.getContainerSize() && rem > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && ItemStack.isSameItemSameComponents(s, target)) {
                int take = Math.min(rem, s.getCount());
                s.shrink(take);
                rem -= take;
            }
        }
    }
}
