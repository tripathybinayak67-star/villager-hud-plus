package dev.villagerhudplus.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.item.trading.TradeSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractVillager.class)
public interface AbstractVillagerAccessor {
    @Accessor("offers")
    void vhp$setOffers(MerchantOffers offers);

    @Invoker("updateTrades")
    void vhp$invokeUpdateTrades(ServerLevel level);

    @Invoker("addOffersFromTradeSet")
    void vhp$invokeAddOffersFromTradeSet(ServerLevel level, MerchantOffers target, ResourceKey<TradeSet> tradeSet);
}
