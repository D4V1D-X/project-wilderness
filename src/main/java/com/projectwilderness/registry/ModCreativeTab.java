package com.projectwilderness.registry;

import com.projectwilderness.WildernessMod;
import com.projectwilderness.tree.TreeSpecies;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

public final class ModCreativeTab {
    private ModCreativeTab() {
    }

    public static void init() {
        CreativeModeTab tab = FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.wilderness"))
                .icon(() -> new ItemStack(ModBlocks.sapling(TreeSpecies.PINE)))
                .displayItems((params, output) -> {
                    for (Block b : ModBlocks.ALL.values()) {
                        output.accept(b);
                    }
                    for (Item i : ModItems.ALL) {
                        output.accept(i);
                    }
                })
                .build();
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, WildernessMod.id("wilderness"), tab);
    }
}
