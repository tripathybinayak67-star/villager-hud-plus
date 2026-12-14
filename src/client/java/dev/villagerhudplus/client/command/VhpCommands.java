package dev.villagerhudplus.client.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.villagerhudplus.client.VillagerHudPlusClient;
import dev.villagerhudplus.client.config.HudConfig;
import dev.villagerhudplus.client.data.ClientVillagerCache;
import dev.villagerhudplus.client.eval.TradeEvaluator;
import dev.villagerhudplus.client.ui.ConfigScreen;
import dev.villagerhudplus.net.VillagerSnapshotPayload;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.Locale;

public final class VhpCommands {
    private VhpCommands() {}

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommands.literal("vhp")
                    .then(ClientCommands.literal("toggle").executes(ctx -> {
                        HudConfig cfg = HudConfig.get();
                        cfg.hudMode = cfg.hudMode == HudConfig.HudMode.OFF ? HudConfig.HudMode.FULL : HudConfig.HudMode.OFF;
                        HudConfig.save();
                        reply(ctx.getSource(), "HUD mode: " + cfg.hudMode.name());
                        return 1;
                    }))
                    .then(ClientCommands.literal("mode")
                            .then(ClientCommands.argument("mode", StringArgumentType.word()).executes(ctx -> {
                                String raw = StringArgumentType.getString(ctx, "mode").toUpperCase(Locale.ROOT);
                                try {
                                    HudConfig.get().hudMode = HudConfig.HudMode.valueOf(raw);
                                    HudConfig.save();
                                    reply(ctx.getSource(), "HUD mode set to " + raw);
                                } catch (IllegalArgumentException e) {
                                    reply(ctx.getSource(), "Valid modes: full, compact, minimal, off");
                                }
                                return 1;
                            })))
                    .then(ClientCommands.literal("anchor")
                            .then(ClientCommands.argument("pos", StringArgumentType.word()).executes(ctx -> {
                                String raw = StringArgumentType.getString(ctx, "pos").toUpperCase(Locale.ROOT);
                                HudConfig.Anchor a = switch (raw) {
                                    case "TOPLEFT", "TOP_LEFT" -> HudConfig.Anchor.TOP_LEFT;
                                    case "TOPRIGHT", "TOP_RIGHT" -> HudConfig.Anchor.TOP_RIGHT;
                                    case "BOTTOMLEFT", "BOTTOM_LEFT" -> HudConfig.Anchor.BOTTOM_LEFT;
                                    default -> HudConfig.Anchor.CROSSHAIR_RIGHT;
                                };
                                HudConfig.get().anchor = a;
                                HudConfig.save();
                                reply(ctx.getSource(), "HUD anchor set to " + a.name());
                                return 1;
                            })))
                    .then(ClientCommands.literal("config").executes(ctx -> {
                        Minecraft mc = Minecraft.getInstance();
                        mc.execute(() -> mc.gui.setScreen(new ConfigScreen(mc.gui.screen())));
                        return 1;
                    }))
                    .then(ClientCommands.literal("pin").executes(ctx -> {
                        int id = VillagerHudPlusClient.getLookedAtEntityId();
                        if (id < 0) {
                            ClientVillagerCache.togglePin(-1);
                            reply(ctx.getSource(), "Cleared pinned villager card.");
                        } else {
                            ClientVillagerCache.togglePin(id);
                            reply(ctx.getSource(), ClientVillagerCache.getPinnedEntityId() == id
                                    ? "Pinned villager card." : "Unpinned villager card.");
                        }
                        return 1;
                    }))
                    .then(ClientCommands.literal("tag").executes(ctx -> {
                        int id = VillagerHudPlusClient.getLookedAtEntityId();
                        ClientVillagerCache.CachedEntry entry = id >= 0 ? ClientVillagerCache.get(id) : null;
                        if (entry == null) {
                            reply(ctx.getSource(), "Look at a villager first.");
                            return 0;
                        }
                        String tag = TradeEvaluator.buildNameplateTag(
                                entry.snapshot().professionKey(), entry.snapshot().unlockedOffers());
                        Minecraft.getInstance().keyboardHandler.setClipboard(tag);
                        reply(ctx.getSource(), "Copied nameplate tag: " + tag);
                        return 1;
                    }))
                    .then(ClientCommands.literal("stats").executes(ctx -> {
                        int trades = ClientVillagerCache.getTradesCompleted();
                        int spent = ClientVillagerCache.getEmeraldsSpent();
                        int earned = ClientVillagerCache.getEmeraldsEarned();
                        int rolls = ClientVillagerCache.getTotalRolls();
                        String best = ClientVillagerCache.getBestDealNote();
                        reply(ctx.getSource(), "Trades: " + trades + " | Spent: " + spent + "e | Earned: " + earned
                                + "e | Rolls: " + rolls + (best.isEmpty() ? "" : " | Best: " + best));
                        return 1;
                    }))
                    .then(ClientCommands.literal("find")
                            .then(ClientCommands.argument("query", StringArgumentType.greedyString()).executes(ctx -> {
                                String q = StringArgumentType.getString(ctx, "query").toLowerCase(Locale.ROOT);
                                Minecraft mc = Minecraft.getInstance();
                                int hits = 0;
                                for (ClientVillagerCache.CachedEntry entry : ClientVillagerCache.all()) {
                                    VillagerSnapshotPayload snap = entry.snapshot();
                                    Entity e = mc.level != null ? mc.level.getEntity(snap.entityId()) : null;
                                    for (MerchantOffer o : snap.unlockedOffers()) {
                                        String desc = TradeEvaluator.describeResult(o);
                                        if (desc.toLowerCase(Locale.ROOT).contains(q)) {
                                            BlockPos pos = e != null ? e.blockPosition() : BlockPos.ZERO;
                                            int cost = TradeEvaluator.emeraldCost(o);
                                            reply(ctx.getSource(), TradeEvaluator.capitalize(snap.professionKey())
                                                    + " @ " + pos.getX() + "," + pos.getY() + "," + pos.getZ()
                                                    + " -> " + desc + " (" + cost + "e)");
                                            hits++;
                                        }
                                    }
                                }
                                if (hits == 0) {
                                    reply(ctx.getSource(), "No cached villagers match '" + q + "'.");
                                }
                                return hits;
                            })))
                    .then(ClientCommands.literal("wish")
                            .then(ClientCommands.literal("list").executes(ctx -> {
                                var list = HudConfig.get().wishlist;
                                if (list.isEmpty()) {
                                    reply(ctx.getSource(), "Wishlist is empty.");
                                } else {
                                    for (HudConfig.WishEntry w : list) {
                                        reply(ctx.getSource(), "- " + w.query + " (<= " + w.maxEmeralds + "e)");
                                    }
                                }
                                return 1;
                            }))
                            .then(ClientCommands.literal("clear").executes(ctx -> {
                                HudConfig.get().wishlist.clear();
                                HudConfig.save();
                                reply(ctx.getSource(), "Wishlist cleared.");
                                return 1;
                            }))
                            .then(ClientCommands.literal("add")
                                    .then(ClientCommands.argument("query", StringArgumentType.word())
                                            .executes(ctx -> addWish(ctx.getSource(), StringArgumentType.getString(ctx, "query"), 64))
                                            .then(ClientCommands.argument("maxEmeralds", IntegerArgumentType.integer(1, 64))
                                                    .executes(ctx -> addWish(
                                                            ctx.getSource(),
                                                            StringArgumentType.getString(ctx, "query"),
                                                            IntegerArgumentType.getInteger(ctx, "maxEmeralds"))))))
                            .then(ClientCommands.literal("remove")
                                    .then(ClientCommands.argument("query", StringArgumentType.word()).executes(ctx -> {
                                        String q = StringArgumentType.getString(ctx, "query").toLowerCase(Locale.ROOT);
                                        boolean removed = HudConfig.get().wishlist.removeIf(w -> w.query.equalsIgnoreCase(q));
                                        HudConfig.save();
                                        reply(ctx.getSource(), removed ? "Removed '" + q + "' from wishlist." : "Not found: " + q);
                                        return 1;
                                    }))))
                    .then(ClientCommands.literal("sniper")
                            .then(ClientCommands.literal("list").executes(ctx -> {
                                var rules = HudConfig.get().sniperRules;
                                if (rules.isEmpty()) {
                                    reply(ctx.getSource(), "No sniper rules set (Auto-Roll will use wishlist).");
                                } else {
                                    for (HudConfig.SniperRule r : rules) {
                                        reply(ctx.getSource(), "- " + r.enchant + " >= Lv." + r.minLevel + " (<= " + r.maxEmeralds + "e)");
                                    }
                                }
                                return 1;
                            }))
                            .then(ClientCommands.literal("clear").executes(ctx -> {
                                HudConfig.get().sniperRules.clear();
                                HudConfig.save();
                                reply(ctx.getSource(), "Cleared sniper rules.");
                                return 1;
                            }))
                            .then(ClientCommands.literal("add")
                                    .then(ClientCommands.argument("enchant", StringArgumentType.word())
                                            .executes(ctx -> addSniper(ctx.getSource(), StringArgumentType.getString(ctx, "enchant"), 1, 64))
                                            .then(ClientCommands.argument("minLevel", IntegerArgumentType.integer(1, 5))
                                                    .executes(ctx -> addSniper(
                                                            ctx.getSource(),
                                                            StringArgumentType.getString(ctx, "enchant"),
                                                            IntegerArgumentType.getInteger(ctx, "minLevel"),
                                                            64))
                                                    .then(ClientCommands.argument("maxEmeralds", IntegerArgumentType.integer(1, 64))
                                                            .executes(ctx -> addSniper(
                                                                    ctx.getSource(),
                                                                    StringArgumentType.getString(ctx, "enchant"),
                                                                    IntegerArgumentType.getInteger(ctx, "minLevel"),
                                                                    IntegerArgumentType.getInteger(ctx, "maxEmeralds"))))))))
                    .then(ClientCommands.literal("reload").executes(ctx -> {
                        HudConfig.load();
                        reply(ctx.getSource(), "Reloaded Villager HUD Plus config.");
                        return 1;
                    }))
            );
        });
    }

    private static int addWish(FabricClientCommandSource src, String query, int maxEmeralds) {
        HudConfig.get().wishlist.add(new HudConfig.WishEntry(query, maxEmeralds));
        HudConfig.save();
        reply(src, "Added wishlist target: " + query + " <= " + maxEmeralds + "e");
        return 1;
    }

    private static int addSniper(FabricClientCommandSource src, String enchant, int minLvl, int maxEmeralds) {
        HudConfig.get().sniperRules.add(new HudConfig.SniperRule(enchant, minLvl, maxEmeralds));
        HudConfig.save();
        reply(src, "Added sniper rule: " + enchant + " Lv." + minLvl + "+ <= " + maxEmeralds + "e");
        return 1;
    }

    private static void reply(FabricClientCommandSource src, String msg) {
        src.sendFeedback(Component.literal("[VHP] " + msg));
    }
}
