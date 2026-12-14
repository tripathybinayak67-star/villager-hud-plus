package dev.villagerhudplus.mixin;

import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Villager.class)
public interface VillagerAccessor {
    @Accessor("lastRestockGameTime")
    long vhp$getLastRestockGameTime();

    @Accessor("numberOfRestocksToday")
    int vhp$getNumberOfRestocksToday();

    @Accessor("foodLevel")
    int vhp$getFoodLevel();

    @Invoker("countFoodPointsInInventory")
    int vhp$invokeCountFoodPointsInInventory();

    @Invoker("resetSpecialPrices")
    void vhp$invokeResetSpecialPrices();

    @Invoker("updateSpecialPrices")
    void vhp$invokeUpdateSpecialPrices(Player player);
}
