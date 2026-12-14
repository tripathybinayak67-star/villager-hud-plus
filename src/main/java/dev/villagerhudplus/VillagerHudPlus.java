package dev.villagerhudplus;

import dev.villagerhudplus.net.BulkTradePayload;
import dev.villagerhudplus.net.CycleTradePayload;
import dev.villagerhudplus.net.RequestSnapshotPayload;
import dev.villagerhudplus.net.VillagerSnapshotPayload;
import dev.villagerhudplus.server.VillagerSyncService;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class VillagerHudPlus implements ModInitializer {
    public static final String MOD_ID = "villagerhudplus";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(RequestSnapshotPayload.TYPE, RequestSnapshotPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CycleTradePayload.TYPE, CycleTradePayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(BulkTradePayload.TYPE, BulkTradePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(VillagerSnapshotPayload.TYPE, VillagerSnapshotPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(RequestSnapshotPayload.TYPE, VillagerSyncService::handleSnapshotRequest);
        ServerPlayNetworking.registerGlobalReceiver(CycleTradePayload.TYPE, VillagerSyncService::handleCycleTrade);
        ServerPlayNetworking.registerGlobalReceiver(BulkTradePayload.TYPE, VillagerSyncService::handleBulkTrade);
    }
}
