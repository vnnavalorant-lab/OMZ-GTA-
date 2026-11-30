package com.example.omz.registry;

import com.example.omz.OmzMod;
import com.example.omz.entity.UrbanFighterEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, OmzMod.MODID);

    public static final RegistryObject<EntityType<UrbanFighterEntity>> URBAN_FIGHTER = ENTITIES.register(
            "urban_fighter",
            () -> EntityType.Builder.of(UrbanFighterEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.7F)
                    .clientTrackingRange(8)
                    .build("urban_fighter"));

    @Mod.EventBusSubscriber(modid = OmzMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Events {
        @SubscribeEvent
        public static void attributes(EntityAttributeCreationEvent event) {
            event.put(URBAN_FIGHTER.get(), UrbanFighterEntity.createAttributes().build());
        }
    }
}
