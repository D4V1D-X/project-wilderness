package com.projectwilderness.registry;

import com.projectwilderness.WildernessMod;
import com.projectwilderness.item.BandageItem;
import com.projectwilderness.item.CanteenItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;

public final class ModItems {
    private ModItems() {
    }

    /** Non-block items, in creative-tab order. */
    public static final List<Item> ALL = new ArrayList<>();

    public static Item CANTEEN;
    public static Item BANDAGE;
    public static Item BLUEBERRIES;
    public static Item RAW_VENISON;
    public static Item COOKED_VENISON;
    public static Item RAW_BEAR_MEAT;
    public static Item COOKED_BEAR_MEAT;
    public static Item ANIMAL_HIDE;
    public static Item DEER_SPAWN_EGG;
    public static Item BEAR_SPAWN_EGG;

    private static Item register(String name, Item item) {
        Registry.register(BuiltInRegistries.ITEM, WildernessMod.id(name), item);
        ALL.add(item);
        return item;
    }

    private static FoodProperties food(int nutrition, float saturation) {
        return new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).build();
    }

    public static void init() {
        CANTEEN = register("canteen", new CanteenItem(new Item.Properties()));
        BANDAGE = register("bandage", new BandageItem(new Item.Properties()));
        BLUEBERRIES = register("blueberries", new Item(new Item.Properties().food(food(2, 0.2f))));
        RAW_VENISON = register("raw_venison", new Item(new Item.Properties().food(food(3, 0.3f))));
        COOKED_VENISON = register("cooked_venison", new Item(new Item.Properties().food(food(8, 0.8f))));
        RAW_BEAR_MEAT = register("raw_bear_meat", new Item(new Item.Properties().food(food(3, 0.3f))));
        COOKED_BEAR_MEAT = register("cooked_bear_meat", new Item(new Item.Properties().food(food(9, 0.9f))));
        ANIMAL_HIDE = register("animal_hide", new Item(new Item.Properties()));
        DEER_SPAWN_EGG = register("deer_spawn_egg", new SpawnEggItem(ModEntities.DEER, 0x8E6440, 0xD8C4A8, new Item.Properties()));
        BEAR_SPAWN_EGG = register("bear_spawn_egg", new SpawnEggItem(ModEntities.BEAR, 0x4A3222, 0x7A5A40, new Item.Properties()));
    }
}
