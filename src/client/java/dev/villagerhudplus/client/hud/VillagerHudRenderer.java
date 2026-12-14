package dev.villagerhudplus.client.hud;

import dev.villagerhudplus.client.VillagerHudPlusClient;
import dev.villagerhudplus.client.config.HudConfig;
import dev.villagerhudplus.client.data.ClientVillagerCache;
import dev.villagerhudplus.client.eval.TradeEvaluator;
import dev.villagerhudplus.net.VillagerSnapshotPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.ArrayList;
import java.util.List;

public final class VillagerHudRenderer {
    private static final int BG_MAIN = 0xD910151C;
    private static final int BG_HEADER = 0xE618222E;
    private static final int BORDER_DEFAULT = 0xFF2E4057;
    private static final int BORDER_WISH = 0xFF39D98A;
    private static final int BORDER_THREAT = 0xFFFF5C5C;
    private static final int TEXT_PRIMARY = 0xFFF2F5F9;
    private static final int TEXT_MUTED = 0xFF9AA8B8;
    private static final int TEXT_LOCKED = 0xFF7D8B99;
    private static final int TEXT_GREEN = 0xFF5CE68A;
    private static final int TEXT_GOLD = 0xFFFFD166;
    private static final int TEXT_RED = 0xFFFF6B6B;
    private static final int TEXT_AQUA = 0xFF64DFDF;

    private VillagerHudRenderer() {}

    public static void render(GuiGraphicsExtractor gfx) {
        Minecraft mc = Minecraft.getInstance();
        HudConfig cfg = HudConfig.get();
        if (mc.player == null || mc.level == null || mc.gui.screen() != null || cfg.hudMode == HudConfig.HudMode.OFF) {
            return;
        }

        int targetId = VillagerHudPlusClient.getLookedAtEntityId();
        ClientVillagerCache.CachedEntry active = targetId >= 0 ? ClientVillagerCache.get(targetId) : null;

        if (active != null) {
            Entity ent = mc.level.getEntity(targetId);
            boolean showDetails = cfg.hudMode == HudConfig.HudMode.FULL
                    && (!cfg.sneakForDetails || mc.player.isShiftKeyDown());
            drawMainCard(gfx, mc, active.snapshot(), active.fromServer(), ent, cfg, showDetails, false);
        }

        int pinnedId = ClientVillagerCache.getPinnedEntityId();
        if (pinnedId >= 0 && pinnedId != targetId) {
            ClientVillagerCache.CachedEntry pinned = ClientVillagerCache.get(pinnedId);
            if (pinned != null) {
                Entity pe = mc.level.getEntity(pinnedId);
                drawMainCard(gfx, mc, pinned.snapshot(), pinned.fromServer(), pe, cfg, false, true);
            }
        }

        if (cfg.showWishlistRadar && !cfg.wishlist.isEmpty()) {
            drawWishlistRadar(gfx, mc, cfg);
        }
    }

    private static void drawMainCard(
            GuiGraphicsExtractor gfx,
            Minecraft mc,
            VillagerSnapshotPayload snap,
            boolean fromServer,
            Entity entity,
            HudConfig cfg,
            boolean showDetails,
            boolean pinnedMode
    ) {
        Font font = mc.font;
        boolean wishMatch = ClientVillagerCache.hasWishlistMatch(snap, cfg);
        int width = cfg.hudMode == HudConfig.HudMode.MINIMAL || pinnedMode ? 176 : 232;

        List<Row> rows = buildRows(snap, fromServer, entity, mc, cfg, showDetails, pinnedMode);

        int headerHeight = snap.kind() == VillagerSnapshotPayload.KIND_VILLAGER ? 28 : 20;
        int contentHeight = 6;
        for (Row r : rows) {
            contentHeight += r.height();
        }
        int totalHeight = headerHeight + contentHeight + 4;

        int sw = gfx.guiWidth();
        int sh = gfx.guiHeight();
        int x;
        int y;

        if (pinnedMode) {
            x = sw - width - 8;
            y = 8;
        } else {
            switch (cfg.anchor) {
                case TOP_LEFT -> {
                    x = 8;
                    y = 8;
                }
                case TOP_RIGHT -> {
                    x = sw - width - 8;
                    y = 8;
                }
                case BOTTOM_LEFT -> {
                    x = 8;
                    y = Math.max(8, sh - totalHeight - 28);
                }
                default -> {
                    x = (sw / 2) + 14;
                    y = Math.max(8, Math.min(sh - totalHeight - 8, (sh / 2) - (totalHeight / 2)));
                }
            }
        }

        int border = snap.threatNearby() ? BORDER_THREAT : (wishMatch ? BORDER_WISH : BORDER_DEFAULT);
        gfx.fill(x, y, x + width, y + totalHeight, BG_MAIN);
        gfx.fill(x, y, x + width, y + headerHeight, BG_HEADER);
        gfx.outline(x, y, width, totalHeight, border);

        String title = buildTitle(snap, pinnedMode);
        gfx.text(font, title, x + 6, y + 5, wishMatch ? TEXT_GREEN : TEXT_PRIMARY, true);

        if (snap.kind() == VillagerSnapshotPayload.KIND_VILLAGER) {
            String tierBadge = TradeEvaluator.levelName(snap.level()) + " Lv." + snap.level();
            int bw = font.width(tierBadge);
            gfx.text(font, tierBadge, x + width - bw - 6, y + 5, TEXT_GOLD, true);

            int barX = x + 6;
            int barY = y + 18;
            int barW = width - 12;
            gfx.fill(barX, barY, barX + barW, barY + 4, 0xFF263240);
            float progress = xpProgress(snap.level(), snap.xp());
            int fillW = Math.round(barW * progress);
            int barColor = snap.xp() == 0 ? 0xFF5AA9E6 : 0xFF39D98A;
            if (fillW > 0) {
                gfx.fill(barX, barY, barX + fillW, barY + 4, barColor);
            }
        } else if (snap.kind() == VillagerSnapshotPayload.KIND_WANDERING_TRADER) {
            String timer = "Despawn " + TradeEvaluator.formatTicks(snap.despawnTicks());
            gfx.text(font, timer, x + width - font.width(timer) - 6, y + 5, TEXT_AQUA, true);
        } else if (snap.kind() == VillagerSnapshotPayload.KIND_ZOMBIE_VILLAGER) {
            String status = snap.conversionTicks() > 0
                    ? "Curing " + TradeEvaluator.formatTicks(snap.conversionTicks())
                    : "Infected";
            gfx.text(font, status, x + width - font.width(status) - 6, y + 5,
                    snap.conversionTicks() > 0 ? TEXT_GREEN : TEXT_RED, true);
        }

        int curY = y + headerHeight + 4;
        for (Row r : rows) {
            r.draw(gfx, font, x + 6, curY, width - 12);
            curY += r.height();
        }
    }

    private static List<Row> buildRows(
            VillagerSnapshotPayload snap,
            boolean fromServer,
            Entity entity,
            Minecraft mc,
            HudConfig cfg,
            boolean showDetails,
            boolean pinnedMode
    ) {
        List<Row> rows = new ArrayList<>();

        if (snap.kind() == VillagerSnapshotPayload.KIND_ZOMBIE_VILLAGER) {
            String prof = TradeEvaluator.capitalize(snap.professionKey());
            String biome = TradeEvaluator.capitalize(snap.biomeKey());
            rows.add(new TextRow("Preserved: " + prof + " (" + biome + ")", TEXT_PRIMARY));
            if (snap.conversionTicks() > 0) {
                rows.add(new TextRow("Curing timer: " + TradeEvaluator.formatTicks(snap.conversionTicks()), TEXT_GREEN));
            } else {
                rows.add(new TextRow("Use Weakness + Golden Apple to cure", TEXT_MUTED));
            }
            return rows;
        }

        if (snap.unlockedOffers().isEmpty()) {
            String emptyMsg = snap.professionKey().equals("nitwit")
                    ? "Nitwit (cannot take a job)"
                    : (snap.professionKey().equals("none")
                        ? "Unemployed (place a workstation)"
                        : (fromServer ? "No trades generated yet" : "Open villager once to cache trades"));
            rows.add(new TextRow(emptyMsg, TEXT_MUTED));
        } else {
            int limit = pinnedMode ? 4 : (cfg.hudMode == HudConfig.HudMode.MINIMAL ? 3 : snap.unlockedOffers().size());
            for (int i = 0; i < Math.min(limit, snap.unlockedOffers().size()); i++) {
                MerchantOffer offer = snap.unlockedOffers().get(i);
                rows.add(new TradeRow(offer, false, 0, cfg));
            }
        }

        if (cfg.showLockedTrades && !pinnedMode && cfg.hudMode != HudConfig.HudMode.MINIMAL && !snap.lockedOffers().isEmpty()) {
            rows.add(new TextRow("Locked Future Tiers:", TEXT_LOCKED));
            int cap = Math.min(cfg.maxLockedPreviewRows, snap.lockedOffers().size());
            for (int i = 0; i < cap; i++) {
                VillagerSnapshotPayload.LockedTierOffer lo = snap.lockedOffers().get(i);
                rows.add(new TradeRow(lo.offer(), true, lo.tier(), cfg));
            }
            if (snap.lockedOffers().size() > cap) {
                rows.add(new TextRow("+" + (snap.lockedOffers().size() - cap) + " more locked trades...", TEXT_LOCKED));
            }
        }

        if (!showDetails || snap.kind() != VillagerSnapshotPayload.KIND_VILLAGER) {
            if (cfg.sneakForDetails && cfg.hudMode == HudConfig.HudMode.FULL && !pinnedMode) {
                rows.add(new TextRow("[Hold Shift for telemetry]", TEXT_MUTED));
            }
            return rows;
        }

        if (cfg.showReputation && fromServer) {
            String repLine = "Rep: " + snap.reputation()
                    + " (Cure " + snap.majorPositive() + " | Trade " + snap.tradingGossip() + ")";
            int col = snap.reputation() > 0 ? TEXT_GREEN : (snap.reputation() < 0 ? TEXT_RED : TEXT_MUTED);
            rows.add(new TextRow(repLine, col));
        }

        if (cfg.showCuringRoi && !snap.unlockedOffers().isEmpty()) {
            int save = TradeEvaluator.estimateSingleCureSavings(snap.unlockedOffers());
            if (save > 0) {
                rows.add(new TextRow("Cure ROI: saves ~" + save + "e across offers", TEXT_GOLD));
            }
        }

        if (cfg.showRestockTimer && fromServer) {
            String state = snap.workingHours() ? "Work" : "Off-hours";
            String cd = snap.restockCooldownTicks() > 0
                    ? " | next " + TradeEvaluator.formatTicks(snap.restockCooldownTicks())
                    : " | ready";
            rows.add(new TextRow("Restocks: " + snap.restocksToday() + "/2 (" + state + ")" + cd, TEXT_AQUA));
        }

        if (cfg.showWorkstationCoords && fromServer) {
            String jobStr = snap.jobPos().map(p -> formatPos(p, entity)).orElse("UNLINKED");
            String bedStr = snap.bedPos().map(p -> formatPos(p, entity)).orElse("HOMELESS");
            int col = (snap.jobPos().isEmpty() || snap.bedPos().isEmpty()) ? TEXT_RED : TEXT_MUTED;
            rows.add(new TextRow("Job: " + jobStr + " | Bed: " + bedStr, col));
        }

        if (cfg.showBreedingInfo && fromServer) {
            String breed = snap.canBreed() ? "READY" : snap.foodPoints() + "/12 food";
            rows.add(new TextRow("Breeding: " + breed, snap.canBreed() ? TEXT_GREEN : TEXT_MUTED));
        }

        if (cfg.showGolemStatus && fromServer) {
            String golem = snap.threatNearby()
                    ? "PANIC: Hostile mob nearby!"
                    : (snap.sleptRecently() ? "Golem pool: Active (slept)" : "Golem pool: Needs sleep");
            rows.add(new TextRow(golem, snap.threatNearby() ? TEXT_RED : TEXT_MUTED));
        }

        if (cfg.showSessionLedger && ClientVillagerCache.getTradesCompleted() > 0) {
            int net = ClientVillagerCache.getEmeraldsEarned() - ClientVillagerCache.getEmeraldsSpent();
            String sign = net >= 0 ? "+" : "";
            rows.add(new TextRow("Session: " + ClientVillagerCache.getTradesCompleted()
                    + " trades (" + sign + net + "e net)", TEXT_MUTED));
        }

        return rows;
    }

    private static void drawWishlistRadar(GuiGraphicsExtractor gfx, Minecraft mc, HudConfig cfg) {
        if (mc.level == null || mc.player == null) return;
        int matchCount = 0;
        double closestDist = Double.MAX_VALUE;
        String closestLabel = "";

        for (ClientVillagerCache.CachedEntry entry : ClientVillagerCache.all()) {
            VillagerSnapshotPayload snap = entry.snapshot();
            if (!ClientVillagerCache.hasWishlistMatch(snap, cfg)) continue;
            Entity e = mc.level.getEntity(snap.entityId());
            if (e == null || !e.isAlive()) continue;
            double dist = e.distanceTo(mc.player);
            if (dist > 48.0) continue;
            matchCount++;
            if (dist < closestDist) {
                closestDist = dist;
                closestLabel = TradeEvaluator.capitalize(snap.professionKey());
            }
        }

        if (matchCount == 0) return;

        String label = "Wish Radar: " + matchCount + " nearby (" + closestLabel + " " + Math.round(closestDist) + "m)";
        Font font = mc.font;
        int w = font.width(label) + 12;
        int x = (gfx.guiWidth() - w) / 2;
        int y = 6;
        gfx.fill(x, y, x + w, y + 16, BG_MAIN);
        gfx.outline(x, y, w, 16, BORDER_WISH);
        gfx.text(font, label, x + 6, y + 4, TEXT_GREEN, true);
    }

    private static String buildTitle(VillagerSnapshotPayload snap, boolean pinned) {
        String prefix = pinned ? "[PIN] " : "";
        if (snap.kind() == VillagerSnapshotPayload.KIND_WANDERING_TRADER) {
            return prefix + "Wandering Trader";
        }
        if (snap.kind() == VillagerSnapshotPayload.KIND_ZOMBIE_VILLAGER) {
            return prefix + "Zombie Villager";
        }
        String prof = TradeEvaluator.capitalize(snap.professionKey());
        String biome = TradeEvaluator.capitalize(snap.biomeKey());
        String lockTag = snap.xp() == 0 && !snap.professionKey().equals("none") && !snap.professionKey().equals("nitwit")
                ? " [Unlocked]" : "";
        return prefix + prof + " · " + biome + lockTag;
    }

    private static float xpProgress(int level, int xp) {
        if (level >= VillagerData.MAX_VILLAGER_LEVEL) {
            return 1.0f;
        }
        int min = VillagerData.getMinXpPerLevel(level);
        int max = VillagerData.getMaxXpPerLevel(level);
        if (max <= min) return 0f;
        return Math.max(0f, Math.min(1f, (float) (xp - min) / (max - min)));
    }

    private static String formatPos(BlockPos pos, Entity ref) {
        if (ref != null) {
            int dist = (int) Math.round(Math.sqrt(ref.blockPosition().distSqr(pos)));
            return pos.getX() + "," + pos.getY() + "," + pos.getZ() + " (" + dist + "m)";
        }
        return pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    private interface Row {
        int height();
        void draw(GuiGraphicsExtractor gfx, Font font, int x, int y, int maxWidth);
    }

    private record TextRow(String text, int color) implements Row {
        @Override
        public int height() {
            return 11;
        }

        @Override
        public void draw(GuiGraphicsExtractor gfx, Font font, int x, int y, int maxWidth) {
            String trimmed = font.plainSubstrByWidth(text, maxWidth);
            gfx.text(font, trimmed, x, y + 1, color, true);
        }
    }

    private record TradeRow(MerchantOffer offer, boolean locked, int lockedTier, HudConfig cfg) implements Row {
        @Override
        public int height() {
            return 18;
        }

        @Override
        public void draw(GuiGraphicsExtractor gfx, Font font, int x, int y, int maxWidth) {
            int cursorX = x;
            if (locked) {
                String tag = "[L" + lockedTier + "]";
                gfx.text(font, tag, cursorX, y + 5, TEXT_LOCKED, true);
                cursorX += font.width(tag) + 3;
            }

            ItemStack costA = offer.getCostA();
            ItemStack costB = offer.getCostB();
            ItemStack result = offer.getResult();

            gfx.item(costA, cursorX, y);
            String cAStr = String.valueOf(costA.getCount());
            int cAColor = offer.getSpecialPriceDiff() < 0 ? TEXT_GREEN
                    : (offer.getSpecialPriceDiff() > 0 ? TEXT_RED : TEXT_PRIMARY);
            gfx.text(font, cAStr, cursorX + 12, y + 9, locked ? TEXT_LOCKED : cAColor, true);
            cursorX += 22;

            if (!costB.isEmpty()) {
                gfx.item(costB, cursorX, y);
                gfx.text(font, String.valueOf(costB.getCount()), cursorX + 12, y + 9, locked ? TEXT_LOCKED : TEXT_PRIMARY, true);
                cursorX += 22;
            }

            gfx.text(font, "->", cursorX, y + 5, locked ? TEXT_LOCKED : TEXT_MUTED, true);
            cursorX += 13;

            gfx.item(result, cursorX, y);
            if (result.getCount() > 1) {
                gfx.text(font, String.valueOf(result.getCount()), cursorX + 12, y + 9, locked ? TEXT_LOCKED : TEXT_PRIMARY, true);
            }
            cursorX += 19;

            String desc = TradeEvaluator.describeResult(offer);
            if (offer.isOutOfStock() && !locked) {
                desc = "[X] " + desc;
            } else if (TradeEvaluator.isRareWanderingOffer(offer)) {
                desc = "* " + desc;
            }

            String badge = "";
            int badgeCol = TEXT_GOLD;
            if (!locked && cfg.showDealGrades) {
                TradeEvaluator.DealGrade g = TradeEvaluator.gradeOffer(offer);
                if (g != null) {
                    badge = "[" + g.label() + "]";
                    badgeCol = g.color();
                }
            }

            int badgeW = badge.isEmpty() ? 0 : font.width(badge) + 4;
            int avail = Math.max(20, (x + maxWidth) - cursorX - badgeW);
            String clipped = font.plainSubstrByWidth(desc, avail);
            int textCol = locked ? TEXT_LOCKED
                    : (offer.isOutOfStock() ? TEXT_RED
                    : (TradeEvaluator.matchesWishlist(offer, cfg) ? TEXT_GREEN : TEXT_PRIMARY));
            gfx.text(font, clipped, cursorX, y + 5, textCol, true);

            if (!badge.isEmpty()) {
                gfx.text(font, badge, x + maxWidth - font.width(badge), y + 5, badgeCol, true);
            }
        }
    }
}
