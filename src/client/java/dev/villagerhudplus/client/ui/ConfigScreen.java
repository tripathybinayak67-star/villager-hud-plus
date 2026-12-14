package dev.villagerhudplus.client.ui;

import dev.villagerhudplus.client.config.HudConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ConfigScreen extends Screen {
    private final Screen parent;

    public ConfigScreen(Screen parent) {
        super(Component.translatable("screen.villagerhudplus.config"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        HudConfig cfg = HudConfig.get();
        int leftX = this.width / 2 - 155;
        int rightX = this.width / 2 + 5;
        int y = 36;
        int step = 24;

        addRenderableWidget(Button.builder(
                Component.literal("HUD Mode: " + cfg.hudMode.name()),
                btn -> {
                    cfg.hudMode = cfg.hudMode.next();
                    btn.setMessage(Component.literal("HUD Mode: " + cfg.hudMode.name()));
                    HudConfig.save();
                }).bounds(leftX, y, 150, 20).build());

        addRenderableWidget(Button.builder(
                Component.literal("Anchor: " + cfg.anchor.name()),
                btn -> {
                    cfg.anchor = cfg.anchor.next();
                    btn.setMessage(Component.literal("Anchor: " + cfg.anchor.name()));
                    HudConfig.save();
                }).bounds(rightX, y, 150, 20).build());

        y += step;
        addToggle(leftX, y, "Locked Trades", () -> cfg.showLockedTrades, v -> cfg.showLockedTrades = v);
        addToggle(rightX, y, "Sneak For Details", () -> cfg.sneakForDetails, v -> cfg.sneakForDetails = v);

        y += step;
        addToggle(leftX, y, "Deal Grades", () -> cfg.showDealGrades, v -> cfg.showDealGrades = v);
        addToggle(rightX, y, "Curing ROI", () -> cfg.showCuringRoi, v -> cfg.showCuringRoi = v);

        y += step;
        addToggle(leftX, y, "Restock Timer", () -> cfg.showRestockTimer, v -> cfg.showRestockTimer = v);
        addToggle(rightX, y, "Job & Bed Coords", () -> cfg.showWorkstationCoords, v -> cfg.showWorkstationCoords = v);

        y += step;
        addToggle(leftX, y, "Breeding Scanner", () -> cfg.showBreedingInfo, v -> cfg.showBreedingInfo = v);
        addToggle(rightX, y, "Golem & Panic", () -> cfg.showGolemStatus, v -> cfg.showGolemStatus = v);

        y += step;
        addToggle(leftX, y, "Reputation & Gossip", () -> cfg.showReputation, v -> cfg.showReputation = v);
        addToggle(rightX, y, "Wishlist Radar", () -> cfg.showWishlistRadar, v -> cfg.showWishlistRadar = v);

        y += step;
        addToggle(leftX, y, "God-Roll Chime", () -> cfg.godRollChime, v -> cfg.godRollChime = v);
        addToggle(rightX, y, "Lock Safety Guard", () -> cfg.lockSafetyGuard, v -> cfg.lockSafetyGuard = v);

        y += step;
        addToggle(leftX, y, "Session Ledger", () -> cfg.showSessionLedger, v -> cfg.showSessionLedger = v);
        addRenderableWidget(Button.builder(
                Component.literal("Range: " + (int) cfg.maxInspectRange + "m"),
                btn -> {
                    cfg.maxInspectRange = cfg.maxInspectRange >= 24.0 ? 6.0 : cfg.maxInspectRange + 3.0;
                    btn.setMessage(Component.literal("Range: " + (int) cfg.maxInspectRange + "m"));
                    HudConfig.save();
                }).bounds(rightX, y, 150, 20).build());

        addRenderableWidget(Button.builder(
                Component.literal("Done"),
                btn -> {
                    HudConfig.save();
                    if (this.minecraft != null) {
                        this.minecraft.gui.setScreen(parent);
                    }
                }).bounds(this.width / 2 - 75, this.height - 28, 150, 20).build());
    }

    private void addToggle(int x, int y, String label, BoolGet getter, BoolSet setter) {
        addRenderableWidget(Button.builder(
                Component.literal(label + ": " + (getter.get() ? "ON" : "OFF")),
                btn -> {
                    boolean next = !getter.get();
                    setter.set(next);
                    btn.setMessage(Component.literal(label + ": " + (next ? "ON" : "OFF")));
                    HudConfig.save();
                }).bounds(x, y, 150, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gfx) {
        super.extractRenderState(gfx);
        gfx.text(this.font, this.title, (this.width - this.font.width(this.title)) / 2, 14, 0xFFFFFFFF, true);
    }

    @Override
    public void onClose() {
        HudConfig.save();
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(parent);
        }
    }

    @FunctionalInterface
    private interface BoolGet { boolean get(); }

    @FunctionalInterface
    private interface BoolSet { void set(boolean v); }
}
