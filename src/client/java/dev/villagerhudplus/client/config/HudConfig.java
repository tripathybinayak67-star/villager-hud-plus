package dev.villagerhudplus.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.villagerhudplus.VillagerHudPlus;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class HudConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("villager-hud-plus.json");

    private static HudConfig instance = new HudConfig();

    public enum HudMode {
        FULL, COMPACT, MINIMAL, OFF;

        public HudMode next() {
            HudMode[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }
    }

    public enum Anchor {
        CROSSHAIR_RIGHT, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT;

        public Anchor next() {
            Anchor[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }
    }

    public static class WishEntry {
        public String query = "";
        public int maxEmeralds = 64;

        public WishEntry() {}

        public WishEntry(String query, int maxEmeralds) {
            this.query = query.toLowerCase();
            this.maxEmeralds = maxEmeralds;
        }
    }

    public static class SniperRule {
        public String enchant = "";
        public int minLevel = 1;
        public int maxEmeralds = 64;

        public SniperRule() {}

        public SniperRule(String enchant, int minLevel, int maxEmeralds) {
            this.enchant = enchant.toLowerCase();
            this.minLevel = minLevel;
            this.maxEmeralds = maxEmeralds;
        }
    }

    public HudMode hudMode = HudMode.FULL;
    public Anchor anchor = Anchor.CROSSHAIR_RIGHT;
    public boolean showLockedTrades = true;
    public boolean sneakForDetails = false;
    public boolean showDealGrades = true;
    public boolean showCuringRoi = true;
    public boolean showRestockTimer = true;
    public boolean showWorkstationCoords = true;
    public boolean showBreedingInfo = true;
    public boolean showGolemStatus = true;
    public boolean showReputation = true;
    public boolean showWishlistRadar = true;
    public boolean godRollChime = true;
    public boolean lockSafetyGuard = true;
    public boolean showSessionLedger = true;
    public int autoRollIntervalTicks = 4;
    public double maxInspectRange = 12.0;
    public int maxLockedPreviewRows = 6;
    public List<WishEntry> wishlist = new ArrayList<>();
    public List<SniperRule> sniperRules = new ArrayList<>();

    public static HudConfig get() {
        return instance;
    }

    public static void load() {
        if (!Files.exists(FILE)) {
            instance = defaultConfig();
            save();
            return;
        }
        try {
            String raw = Files.readString(FILE);
            HudConfig parsed = GSON.fromJson(raw, HudConfig.class);
            if (parsed != null) {
                if (parsed.wishlist == null) parsed.wishlist = new ArrayList<>();
                if (parsed.sniperRules == null) parsed.sniperRules = new ArrayList<>();
                if (parsed.hudMode == null) parsed.hudMode = HudMode.FULL;
                if (parsed.anchor == null) parsed.anchor = Anchor.CROSSHAIR_RIGHT;
                instance = parsed;
            }
        } catch (Exception e) {
            VillagerHudPlus.LOG.warn("Failed reading config, falling back to defaults: {}", e.getMessage());
            instance = defaultConfig();
        }
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(instance));
        } catch (IOException e) {
            VillagerHudPlus.LOG.warn("Failed writing config: {}", e.getMessage());
        }
    }

    private static HudConfig defaultConfig() {
        HudConfig cfg = new HudConfig();
        cfg.wishlist.add(new WishEntry("mending", 16));
        cfg.wishlist.add(new WishEntry("unbreaking iii", 20));
        cfg.sniperRules.add(new SniperRule("mending", 1, 14));
        return cfg;
    }
}
