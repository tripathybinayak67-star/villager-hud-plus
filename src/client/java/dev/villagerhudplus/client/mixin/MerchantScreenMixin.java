package dev.villagerhudplus.client.mixin;

import dev.villagerhudplus.client.VillagerHudPlusClient;
import dev.villagerhudplus.client.config.HudConfig;
import dev.villagerhudplus.client.data.ClientVillagerCache;
import dev.villagerhudplus.client.eval.TradeEvaluator;
import dev.villagerhudplus.net.BulkTradePayload;
import dev.villagerhudplus.net.CycleTradePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MerchantScreen.class)
public abstract class MerchantScreenMixin extends AbstractContainerScreen<MerchantMenu> {
    @Shadow
    private int selectedOfferIndex;

    @Unique
    private Button vhp$cycleBtn;

    @Unique
    private Button vhp$autoRollBtn;

    @Unique
    private Button vhp$bulkBtn;

    @Unique
    private boolean vhp$autoRolling = false;

    @Unique
    private int vhp$rollCooldown = 0;

    @Unique
    private int vhp$lastOfferHash = 0;

    protected MerchantScreenMixin(MerchantMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    @Inject(method = "repositionElements", at = @At("TAIL"))
    private void vhp$addTradeControls(CallbackInfo ci) {
        int btnX = this.leftPos + this.imageWidth + 4;
        int btnY = this.topPos + 4;

        this.vhp$cycleBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("button.villagerhudplus.cycle"),
                btn -> vhp$sendCycle()
        ).bounds(btnX, btnY, 64, 20).build());

        this.vhp$autoRollBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("button.villagerhudplus.autoroll"),
                btn -> {
                    this.vhp$autoRolling = !this.vhp$autoRolling;
                    this.vhp$rollCooldown = 0;
                    vhp$updateButtonStates();
                }
        ).bounds(btnX, btnY + 24, 64, 20).build());

        this.vhp$bulkBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("button.villagerhudplus.buy_all"),
                btn -> vhp$sendBulk()
        ).bounds(btnX, btnY + 48, 64, 20).build());

        vhp$updateButtonStates();
    }

    @Inject(method = "tradesChanged", at = @At("TAIL"))
    private void vhp$onTradesChanged(CallbackInfo ci) {
        MerchantOffers offers = this.menu.getOffers();
        int hash = vhp$hashOffers(offers);

        int lookedId = VillagerHudPlusClient.getLookedAtEntityId();
        if (lookedId >= 0) {
            ClientVillagerCache.putLocalFallback(
                    lookedId,
                    this.title.getString().toLowerCase(),
                    "plains",
                    this.menu.getTraderLevel(),
                    this.menu.getTraderXp(),
                    offers
            );
        }

        if (hash != this.vhp$lastOfferHash && this.vhp$lastOfferHash != 0 && this.menu.getTraderXp() == 0) {
            ClientVillagerCache.recordRoll(offers);
            if (this.vhp$autoRolling && TradeEvaluator.anyMatchesSniper(offers, HudConfig.get())) {
                this.vhp$autoRolling = false;
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null) {
                    mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 0.7f, 1.3f);
                }
            }
        }
        this.vhp$lastOfferHash = hash;
        vhp$updateButtonStates();
    }

    @Inject(method = "extractContents", at = @At("TAIL"))
    private void vhp$renderSidePanel(GuiGraphicsExtractor gfx, CallbackInfo ci) {
        vhp$updateButtonStates();
        vhp$tickAutoRoll();

        int panelX = this.leftPos + this.imageWidth + 4;
        int panelY = this.topPos + 74;
        int panelW = 114;

        var history = ClientVillagerCache.getRollHistory();
        if (ClientVillagerCache.getTotalRolls() > 0 || this.vhp$autoRolling) {
            int panelH = 22 + Math.min(5, history.size()) * 11;
            gfx.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xD910151C);
            gfx.outline(panelX, panelY, panelW, panelH, this.vhp$autoRolling ? 0xFF39D98A : 0xFF2E4057);
            String hdr = this.vhp$autoRolling
                    ? "Rolling... (#" + ClientVillagerCache.getTotalRolls() + ")"
                    : "Rolls: " + ClientVillagerCache.getTotalRolls();
            gfx.text(this.font, hdr, panelX + 5, panelY + 5, 0xFFFFD166, true);

            int rowY = panelY + 17;
            for (String item : history) {
                String clipped = this.font.plainSubstrByWidth(item, panelW - 10);
                gfx.text(this.font, clipped, panelX + 5, rowY, 0xFFD6E0EA, true);
                rowY += 11;
            }
        }

        if (HudConfig.get().lockSafetyGuard && vhp$canCycle() && !this.menu.getOffers().isEmpty()) {
            boolean matches = TradeEvaluator.anyMatchesSniper(this.menu.getOffers(), HudConfig.get());
            if (!matches && (!HudConfig.get().wishlist.isEmpty() || !HudConfig.get().sniperRules.isEmpty())) {
                int warnX = this.leftPos;
                int warnY = this.topPos - 16;
                String msg = "0 XP Unlocked - trading now locks these offers";
                int w = this.font.width(msg) + 10;
                gfx.fill(warnX, warnY, warnX + w, warnY + 13, 0xCC4A1414);
                gfx.outline(warnX, warnY, w, 13, 0xFFFF5C5C);
                gfx.text(this.font, msg, warnX + 5, warnY + 3, 0xFFFFB3B3, true);
            }
        }
    }

    @Unique
    private void vhp$tickAutoRoll() {
        if (!this.vhp$autoRolling) {
            return;
        }
        if (!vhp$canCycle()) {
            this.vhp$autoRolling = false;
            return;
        }
        if (TradeEvaluator.anyMatchesSniper(this.menu.getOffers(), HudConfig.get())) {
            this.vhp$autoRolling = false;
            return;
        }
        if (this.vhp$rollCooldown <= 0) {
            vhp$sendCycle();
            this.vhp$rollCooldown = Math.max(2, HudConfig.get().autoRollIntervalTicks * 3);
        } else {
            this.vhp$rollCooldown--;
        }
    }

    @Unique
    private void vhp$sendCycle() {
        if (!vhp$canCycle()) {
            return;
        }
        if (ClientPlayNetworking.canSend(CycleTradePayload.TYPE)) {
            ClientPlayNetworking.send(new CycleTradePayload(this.menu.containerId));
        }
    }

    @Unique
    private void vhp$sendBulk() {
        if (this.selectedOfferIndex < 0 || this.selectedOfferIndex >= this.menu.getOffers().size()) {
            return;
        }
        if (ClientPlayNetworking.canSend(BulkTradePayload.TYPE)) {
            var offer = this.menu.getOffers().get(this.selectedOfferIndex);
            ClientVillagerCache.recordTrade(offer);
            ClientPlayNetworking.send(new BulkTradePayload(this.menu.containerId, this.selectedOfferIndex));
        }
    }

    @Unique
    private boolean vhp$canCycle() {
        return this.menu.getTraderXp() == 0
                && this.menu.getTraderLevel() <= 1
                && ClientPlayNetworking.canSend(CycleTradePayload.TYPE);
    }

    @Unique
    private void vhp$updateButtonStates() {
        boolean canCycle = vhp$canCycle();
        if (this.vhp$cycleBtn != null) {
            this.vhp$cycleBtn.active = canCycle;
        }
        if (this.vhp$autoRollBtn != null) {
            this.vhp$autoRollBtn.active = canCycle;
            this.vhp$autoRollBtn.setMessage(Component.translatable(
                    this.vhp$autoRolling ? "button.villagerhudplus.autoroll_stop" : "button.villagerhudplus.autoroll"
            ));
        }
        if (this.vhp$bulkBtn != null) {
            this.vhp$bulkBtn.active = ClientPlayNetworking.canSend(BulkTradePayload.TYPE)
                    && this.selectedOfferIndex >= 0
                    && this.selectedOfferIndex < this.menu.getOffers().size()
                    && !this.menu.getOffers().get(this.selectedOfferIndex).isOutOfStock();
        }
    }

    @Unique
    private static int vhp$hashOffers(MerchantOffers offers) {
        int h = 1;
        for (var o : offers) {
            h = 31 * h + TradeEvaluator.describeResult(o).hashCode();
            h = 31 * h + TradeEvaluator.emeraldCost(o);
        }
        return h;
    }
}
