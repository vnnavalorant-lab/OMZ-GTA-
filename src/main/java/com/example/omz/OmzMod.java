package com.example.omz;

import com.example.omz.registry.ModEntities;
import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * EXAMPLE main class. If your mod already has one, don't copy this file:
 * just add the line  ModEntities.ENTITIES.register(modEventBus);  to your constructor
 * and use your own MODID / LOGGER in the renderer.
 */
@Mod(OmzMod.MODID)
public class OmzMod {
    public static final String MODID = "omz";
    public static final Logger LOGGER = LogUtils.getLogger();

    public OmzMod() {
        var modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModEntities.ENTITIES.register(modEventBus);
    }
}
