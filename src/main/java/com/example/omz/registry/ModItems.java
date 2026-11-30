package com.example.omz.registry;

import com.example.omz.OmzMod;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, OmzMod.MODID);

    // egg colours (background, spots) taken from each character's texture
    public static final RegistryObject<Item> URBAN_FIGHTER_SPAWN_EGG = ITEMS.register("urban_fighter_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.URBAN_FIGHTER, 0x0878A6, 0xF0F0F0, new Item.Properties()));
    public static final RegistryObject<Item> CHRISTAL_SPAWN_EGG = ITEMS.register("christal_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.CHRISTAL, 0x6B93AF, 0x9A6848, new Item.Properties()));
    public static final RegistryObject<Item> ROXY_SPAWN_EGG = ITEMS.register("roxy_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.ROXY, 0xB61A01, 0xF2D3C3, new Item.Properties()));
    public static final RegistryObject<Item> LILY_SPAWN_EGG = ITEMS.register("lily_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.LILY, 0xC582A3, 0xF7E1EA, new Item.Properties()));

    @Mod.EventBusSubscriber(modid = OmzMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Events {
        @SubscribeEvent
        public static void addToCreativeTabs(BuildCreativeModeTabContentsEvent event) {
            if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
                event.accept(URBAN_FIGHTER_SPAWN_EGG);
                event.accept(CHRISTAL_SPAWN_EGG);
                event.accept(ROXY_SPAWN_EGG);
                event.accept(LILY_SPAWN_EGG);
            }
        }
    }
}
