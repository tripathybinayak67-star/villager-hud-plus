package dev.villagerhudplus.client.eval;

import dev.villagerhudplus.client.config.HudConfig;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class TradeEvaluator {
    private TradeEvaluator() {}

    public record DealGrade(String label, int color, boolean godRoll) {}

    public static String describeResult(MerchantOffer offer) {
        ItemStack result = offer.getResult();
        if (result.isEmpty()) {
            return "";
        }
        String enchants = formatEnchantments(result);
        if (!enchants.isEmpty()) {
            return result.is(Items.ENCHANTED_BOOK) ? enchants : result.getHoverName().getString() + " (" + enchants + ")";
        }
        return result.getHoverName().getString();
    }

    public static String formatEnchantments(ItemStack stack) {
        ItemEnchantments stored = stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
        ItemEnchantments active = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        ItemEnchantments source = !stored.isEmpty() ? stored : active;
        if (source.isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : source.entrySet()) {
            parts.add(Enchantment.getFullname(entry.getKey(), entry.getIntValue()).getString());
        }
        return String.join(", ", parts);
    }

    public static int emeraldCost(MerchantOffer offer) {
        ItemStack a = offer.getCostA();
        ItemStack b = offer.getCostB();
        int total = 0;
        if (a.is(Items.EMERALD)) total += a.getCount();
        if (b.is(Items.EMERALD)) total += b.getCount();
        return total;
    }

    public static DealGrade gradeOffer(MerchantOffer offer) {
        ItemStack result = offer.getResult();
        int price = emeraldCost(offer);
        if (price <= 0) {
            return null;
        }

        ItemEnchantments stored = result.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (result.is(Items.ENCHANTED_BOOK) && !stored.isEmpty()) {
            int maxLvl = 1;
            boolean treasure = false;
            for (Object2IntMap.Entry<Holder<Enchantment>> e : stored.entrySet()) {
                int lvl = e.getIntValue();
                if (lvl > maxLvl) maxLvl = lvl;
                String name = e.getKey().unwrapKey().map(k -> k.identifier().getPath()).orElse("");
                if (name.equals("mending") || name.equals("frost_walker") || name.equals("binding_curse")
                        || name.equals("vanishing_curse")) {
                    treasure = true;
                }
            }
            int minVanilla = (2 + 3 * maxLvl) * (treasure ? 2 : 1);
            int maxVanilla = Math.min(64, (6 + 13 * maxLvl) * (treasure ? 2 : 1));
            float ratio = maxVanilla > minVanilla ? (float) (price - minVanilla) / (maxVanilla - minVanilla) : 0f;

            if (ratio <= 0.12f || price <= minVanilla + 2) {
                return new DealGrade("S+", 0xFF55FF55, true);
            }
            if (ratio <= 0.30f) {
                return new DealGrade("A", 0xFF88FF88, false);
            }
            if (ratio <= 0.55f) {
                return new DealGrade("B", 0xFFFFFF55, false);
            }
            if (ratio <= 0.80f) {
                return new DealGrade("C", 0xFFFFAA00, false);
            }
            return new DealGrade("D", 0xFFFF5555, false);
        }

        if (offer.getSpecialPriceDiff() <= -8) {
            return new DealGrade("A", 0xFF88FF88, false);
        }
        return null;
    }

    public static boolean matchesWishlist(MerchantOffer offer, HudConfig cfg) {
        if (cfg.wishlist.isEmpty()) {
            return false;
        }
        String text = describeResult(offer).toLowerCase(Locale.ROOT);
        int price = emeraldCost(offer);
        for (HudConfig.WishEntry entry : cfg.wishlist) {
            if (entry.query == null || entry.query.isBlank()) continue;
            if (text.contains(entry.query.toLowerCase(Locale.ROOT)) && (price == 0 || price <= entry.maxEmeralds)) {
                return true;
            }
        }
        return false;
    }

    public static boolean matchesSniper(MerchantOffer offer, HudConfig cfg) {
        if (cfg.sniperRules.isEmpty()) {
            return matchesWishlist(offer, cfg);
        }
        ItemStack result = offer.getResult();
        ItemEnchantments stored = result.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
        ItemEnchantments active = result.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        ItemEnchantments ench = !stored.isEmpty() ? stored : active;
        int price = emeraldCost(offer);
        String desc = describeResult(offer).toLowerCase(Locale.ROOT);

        for (HudConfig.SniperRule rule : cfg.sniperRules) {
            if (rule.enchant == null || rule.enchant.isBlank()) continue;
            String needle = rule.enchant.toLowerCase(Locale.ROOT);
            if (price > 0 && price > rule.maxEmeralds) continue;

            if (!ench.isEmpty()) {
                for (Object2IntMap.Entry<Holder<Enchantment>> entry : ench.entrySet()) {
                    String keyPath = entry.getKey().unwrapKey().map(k -> k.identifier().getPath()).orElse("");
                    String full = Enchantment.getFullname(entry.getKey(), entry.getIntValue()).getString().toLowerCase(Locale.ROOT);
                    if ((keyPath.contains(needle) || full.contains(needle)) && entry.getIntValue() >= rule.minLevel) {
                        return true;
                    }
                }
            } else if (desc.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    public static boolean anyMatchesSniper(MerchantOffers offers, HudConfig cfg) {
        for (MerchantOffer o : offers) {
            if (matchesSniper(o, cfg)) {
                return true;
            }
        }
        return false;
    }

    public static int estimateSingleCureSavings(MerchantOffers offers) {
        int saved = 0;
        for (MerchantOffer o : offers) {
            int base = o.getBaseCostA().is(Items.EMERALD) ? o.getBaseCostA().getCount() : 0;
            if (base <= 1) continue;
            int current = o.getCostA().is(Items.EMERALD) ? o.getCostA().getCount() : base;
            int curedDelta = Math.round(25 * o.getPriceMultiplier()) + 5;
            int afterCure = Math.max(1, current - curedDelta);
            saved += Math.max(0, current - afterCure);
        }
        return saved;
    }

    public static String buildNameplateTag(String profession, MerchantOffers offers) {
        for (MerchantOffer o : offers) {
            if (o.getResult().is(Items.ENCHANTED_BOOK)) {
                String ench = formatEnchantments(o.getResult());
                int cost = emeraldCost(o);
                return ench + " (" + cost + "e)";
            }
        }
        if (!offers.isEmpty()) {
            MerchantOffer first = offers.getFirst();
            int cost = emeraldCost(first);
            String label = describeResult(first);
            return cost > 0 ? label + " (" + cost + "e)" : label;
        }
        return capitalize(profession);
    }

    public static boolean isRareWanderingOffer(MerchantOffer offer) {
        ItemStack r = offer.getResult();
        return r.is(Items.NAUTILUS_SHELL)
                || r.is(Items.BLUE_ICE)
                || r.is(Items.PACKED_ICE)
                || r.is(Items.SLIME_BALL)
                || r.is(Items.GUNPOWDER)
                || r.is(Items.PODZOL)
                || r.is(Items.MYCELIUM);
    }

    public static String capitalize(String raw) {
        if (raw == null || raw.isEmpty()) return "None";
        String[] parts = raw.replace('_', ' ').split(" ");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    public static String levelName(int level) {
        return switch (level) {
            case 1 -> "Novice";
            case 2 -> "Apprentice";
            case 3 -> "Journeyman";
            case 4 -> "Expert";
            case 5 -> "Master";
            default -> "Tier " + level;
        };
    }

    public static String formatTicks(int ticks) {
        int secs = Math.max(0, ticks / 20);
        int mins = secs / 60;
        int rem = secs % 60;
        return mins > 0 ? String.format("%dm %02ds", mins, rem) : secs + "s";
    }
}
