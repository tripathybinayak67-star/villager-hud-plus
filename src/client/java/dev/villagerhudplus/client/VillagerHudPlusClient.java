package dev.villagerhudplus.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.villagerhudplus.VillagerHudPlus;
import dev.villagerhudplus.client.command.VhpCommands;
import dev.villagerhudplus.client.config.HudConfig;
import dev.villagerhudplus.client.data.ClientVillagerCache;
import dev.villagerhudplus.client.eval.TradeEvaluator;
import dev.villagerhudplus.client.hud.VillagerHudRenderer;
import dev.villagerhudplus.client.ui.ConfigScreen;
import dev.villagerhudplus.net.RequestSnapshotPayload;
import dev.villagerhudplus.net.VillagerSnapshotPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class VillagerHudPlusClient implements ClientModInitializer {
    private static KeyMapping keyCycleMode;
    private static KeyMapping keyPinCard;
    private static KeyMapping keyOpenConfig;

    private static int lookedAtEntityId = -1;
    private static int pollTickCounter = 0;

    public static int getLookedAtEntityId() {
        return lookedAtEntityId;
    }

    @Override
    public void onInitializeClient() {
        HudConfig.load();

        keyCycleMode = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.villagerhudplus.cycle_mode",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_V,
                KeyMapping.Category.MISC
        ));
        keyPinCard = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.villagerhudplus.pin_villager",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_P,
                KeyMapping.Category.MISC
        ));
        keyOpenConfig = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.villagerhudplus.open_config",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_H,
                KeyMapping.Category.MISC
        ));

        HudElementRegistry.attachElementAfter(
                VanillaHudElements.CROSSHAIR,
                VillagerHudPlus.id("villager_hud"),
                VillagerHudRenderer::render
        );

        ClientPlayNetworking.registerGlobalReceiver(VillagerSnapshotPayload.TYPE, (payload, ctx) ->
                ctx.client().execute(() -> {
                    ClientVillagerCache.putServerSnapshot(payload);
                    checkGodRollChime(ctx.client(), payload);
                })
        );

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientVillagerCache.clearAll();
            ClientVillagerCache.resetRollSession();
            lookedAtEntityId = -1;
        });

        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
        VhpCommands.register();
    }

    private void onClientTick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            lookedAtEntityId = -1;
            return;
        }

        while (keyCycleMode.consumeClick()) {
            HudConfig cfg = HudConfig.get();
            cfg.hudMode = cfg.hudMode.next();
            HudConfig.save();
            mc.player.sendOverlayMessage(Component.literal("Villager HUD: " + cfg.hudMode.name()));
        }

        while (keyPinCard.consumeClick()) {
            if (lookedAtEntityId >= 0) {
                ClientVillagerCache.togglePin(lookedAtEntityId);
                boolean pinned = ClientVillagerCache.getPinnedEntityId() == lookedAtEntityId;
                mc.player.sendOverlayMessage(Component.literal(pinned ? "Pinned villager card" : "Unpinned villager card"));
            } else if (ClientVillagerCache.getPinnedEntityId() >= 0) {
                ClientVillagerCache.togglePin(-1);
                mc.player.sendOverlayMessage(Component.literal("Cleared pinned card"));
            }
        }

        while (keyOpenConfig.consumeClick()) {
            mc.gui.setScreen(new ConfigScreen(mc.gui.screen()));
        }

        Entity target = findLookedAtVillager(mc, HudConfig.get().maxInspectRange);
        lookedAtEntityId = target != null ? target.getId() : -1;

        pollTickCounter++;
        if (pollTickCounter >= 8) {
            pollTickCounter = 0;
            if (lookedAtEntityId >= 0 && ClientPlayNetworking.canSend(RequestSnapshotPayload.TYPE)) {
                ClientPlayNetworking.send(new RequestSnapshotPayload(lookedAtEntityId));
            }
            int pinnedId = ClientVillagerCache.getPinnedEntityId();
            if (pinnedId >= 0 && pinnedId != lookedAtEntityId && ClientPlayNetworking.canSend(RequestSnapshotPayload.TYPE)) {
                ClientPlayNetworking.send(new RequestSnapshotPayload(pinnedId));
            }
        }
    }

    private static Entity findLookedAtVillager(Minecraft mc, double range) {
        Entity cam = mc.getCameraEntity();
        if (cam == null || mc.level == null) {
            return null;
        }
        Vec3 eye = cam.getEyePosition(1.0f);
        Vec3 look = cam.getViewVector(1.0f);
        Vec3 end = eye.add(look.scale(range));
        AABB box = cam.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);

        EntityHitResult hit = ProjectileUtil.getEntityHitResult(
                cam, eye, end, box,
                e -> !e.isSpectator() && e.isPickable()
                        && (e instanceof Villager || e instanceof WanderingTrader || e instanceof ZombieVillager),
                range * range
        );
        return hit != null ? hit.getEntity() : null;
    }

    private static void checkGodRollChime(Minecraft mc, VillagerSnapshotPayload snap) {
        HudConfig cfg = HudConfig.get();
        if (!cfg.godRollChime || mc.player == null) {
            return;
        }
        for (MerchantOffer offer : snap.unlockedOffers()) {
            TradeEvaluator.DealGrade g = TradeEvaluator.gradeOffer(offer);
            if ((g != null && g.godRoll()) || TradeEvaluator.matchesWishlist(offer, cfg)) {
                if (ClientVillagerCache.markGodRollChimed(snap.entityId())) {
                    mc.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.55f, 1.35f);
                }
                return;
            }
        }
    }
}
