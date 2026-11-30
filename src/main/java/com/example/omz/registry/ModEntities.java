package com.example.omz.registry;

import com.example.omz.OmzMod;
import com.example.omz.entity.ChristalEntity;
import com.example.omz.entity.LilyEntity;
import com.example.omz.entity.OmzFighterEntity;
import com.example.omz.entity.RoxyEntity;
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

    public static final RegistryObject<EntityType<UrbanFighterEntity>> URBAN_FIGHTER = fighter("urban_fighter", UrbanFighterEntity::new);
    public static final RegistryObject<EntityType<ChristalEntity>> CHRISTAL = fighter("christal", ChristalEntity::new);
    public static final RegistryObject<EntityType<RoxyEntity>> ROXY = fighter("roxy", RoxyEntity::new);
    public static final RegistryObject<EntityType<LilyEntity>> LILY = fighter("lily", LilyEntity::new);

    private static <T extends OmzFighterEntity> RegistryObject<EntityType<T>> fighter(String name, EntityType.EntityFactory<T> factory) {
        return ENTITIES.register(name, () -> EntityType.Builder.of(factory, MobCategory.MONSTER)
                .sized(OmzFighterEntity.WIDTH, OmzFighterEntity.HEIGHT)
                .clientTrackingRange(8)
                .build(name));
    }

    @Mod.EventBusSubscriber(modid = OmzMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Events {
        @SubscribeEvent
        public static void attributes(EntityAttributeCreationEvent event) {
            event.put(URBAN_FIGHTER.get(), OmzFighterEntity.createAttributes().build());
            event.put(CHRISTAL.get(), OmzFighterEntity.createAttributes().build());
            event.put(ROXY.get(), OmzFighterEntity.createAttributes().build());
            event.put(LILY.get(), OmzFighterEntity.createAttributes().build());
        }
    }
}
