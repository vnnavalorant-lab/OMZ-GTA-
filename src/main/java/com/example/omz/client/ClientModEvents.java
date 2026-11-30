package com.example.omz.client;

import com.example.omz.OmzMod;
import com.example.omz.registry.ModEntities;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = OmzMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientModEvents {

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.URBAN_FIGHTER.get(), ctx -> new OmzFighterRenderer<>(ctx,
                new ResourceLocation(OmzMod.MODID, "textures/entity/urban_character.png"),
                new ResourceLocation(OmzMod.MODID, "models/entity/urban_character.omzmodel")));
        event.registerEntityRenderer(ModEntities.CHRISTAL.get(), ctx -> new OmzFighterRenderer<>(ctx,
                new ResourceLocation(OmzMod.MODID, "textures/entity/christal.png"),
                new ResourceLocation(OmzMod.MODID, "models/entity/christal.omzmodel")));
        event.registerEntityRenderer(ModEntities.ROXY.get(), ctx -> new OmzFighterRenderer<>(ctx,
                new ResourceLocation(OmzMod.MODID, "textures/entity/roxy.png"),
                new ResourceLocation(OmzMod.MODID, "models/entity/roxy.omzmodel")));
        event.registerEntityRenderer(ModEntities.LILY.get(), ctx -> new OmzFighterRenderer<>(ctx,
                new ResourceLocation(OmzMod.MODID, "textures/entity/lily.png"),
                new ResourceLocation(OmzMod.MODID, "models/entity/lily.omzmodel")));
    }

    @SubscribeEvent
    public static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        // re-read the .omzmodel when resources reload (F3+T)
        event.registerReloadListener((ResourceManagerReloadListener) rm -> OmzFighterRenderer.invalidate());
    }
}
