package dev.villagerhudplus.client.data;

import dev.villagerhudplus.client.config.HudConfig;
import dev.villagerhudplus.client.eval.TradeEvaluator;
import dev.villagerhudplus.net.VillagerSnapshotPayload;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientVillagerCache {
    public record CachedEntry(VillagerSnapshotPayload snapshot, long receivedMs, boolean fromServer) {}

    private static final Map<Integer, CachedEntry> ENTRIES = new ConcurrentHashMap<>();
    private static final Set<Integer> CHIMED_ENTITIES = new HashSet<>();
    private static final Deque<String> ROLL_HISTORY = new ArrayDeque<>();

    private static int pinnedEntityId = -1;
    private static int totalRolls = 0;
    private static int emeraldsSpent = 0;
    private static int emeraldsEarned = 0;
    private static int tradesCompleted = 0;
    private static String bestDealNote = "";

    private ClientVillagerCache() {}

    public static void putServerSnapshot(VillagerSnapshotPayload snap) {
        ENTRIES.put(snap.entityId(), new CachedEntry(snap, System.currentTimeMillis(), true));
    }

    public static void putLocalFallback(int entityId, String prof, String biome, int level, int xp, MerchantOffers offers) {
        CachedEntry existing = ENTRIES.get(entityId);
        if (existing != null && existing.fromServer() && (System.currentTimeMillis() - existing.receivedMs()) < 15000L) {
            return;
        }
        MerchantOffers copy = new MerchantOffers();
        for (MerchantOffer o : offers) {
            copy.add(o.copy());
        }
        VillagerSnapshotPayload local = new VillagerSnapshotPayload(
                entityId,
                VillagerSnapshotPayload.KIND_VILLAGER,
                prof, biome, level, xp,
                0, 0, 0, 0, 0,
                0, 0, true,
                Optional.empty(), Optional.empty(),
                0, false, false, false,
                0, 0,
                copy,
                java.util.List.of()
        );
        ENTRIES.put(entityId, new CachedEntry(local, System.currentTimeMillis(), false));
    }

    public static CachedEntry get(int entityId) {
        return ENTRIES.get(entityId);
    }

    public static Collection<CachedEntry> all() {
        return ENTRIES.values();
    }

    public static void clearAll() {
        ENTRIES.clear();
        CHIMED_ENTITIES.clear();
        pinnedEntityId = -1;
    }

    public static boolean markGodRollChimed(int entityId) {
        return CHIMED_ENTITIES.add(entityId);
    }

    public static int getPinnedEntityId() {
        return pinnedEntityId;
    }

    public static void togglePin(int entityId) {
        if (pinnedEntityId == entityId) {
            pinnedEntityId = -1;
        } else {
            pinnedEntityId = entityId;
        }
    }

    public static void recordRoll(MerchantOffers offers) {
        totalRolls++;
        String summary = offers.isEmpty() ? "Empty" : TradeEvaluator.buildNameplateTag("roll", offers);
        ROLL_HISTORY.addFirst("#" + totalRolls + " " + summary);
        while (ROLL_HISTORY.size() > 5) {
            ROLL_HISTORY.removeLast();
        }
    }

    public static void resetRollSession() {
        totalRolls = 0;
        ROLL_HISTORY.clear();
    }

    public static int getTotalRolls() {
        return totalRolls;
    }

    public static Deque<String> getRollHistory() {
        return ROLL_HISTORY;
    }

    public static void recordTrade(MerchantOffer offer) {
        tradesCompleted++;
        if (offer.getCostA().is(Items.EMERALD)) emeraldsSpent += offer.getCostA().getCount();
        if (offer.getCostB().is(Items.EMERALD)) emeraldsSpent += offer.getCostB().getCount();
        if (offer.getResult().is(Items.EMERALD)) emeraldsEarned += offer.getResult().getCount();

        TradeEvaluator.DealGrade grade = TradeEvaluator.gradeOffer(offer);
        if (grade != null && grade.godRoll()) {
            bestDealNote = TradeEvaluator.describeResult(offer) + " (" + TradeEvaluator.emeraldCost(offer) + "e)";
        }
    }

    public static int getEmeraldsSpent() { return emeraldsSpent; }
    public static int getEmeraldsEarned() { return emeraldsEarned; }
    public static int getTradesCompleted() { return tradesCompleted; }
    public static String getBestDealNote() { return bestDealNote; }

    public static boolean hasWishlistMatch(VillagerSnapshotPayload snap, HudConfig cfg) {
        for (MerchantOffer o : snap.unlockedOffers()) {
            if (TradeEvaluator.matchesWishlist(o, cfg)) {
                return true;
            }
        }
        return false;
    }
}
