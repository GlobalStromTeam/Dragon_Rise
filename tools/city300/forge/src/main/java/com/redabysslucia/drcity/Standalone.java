package com.redabysslucia.drcity;

import com.redabysslucia.dragonrise_reforge.worldgen.city.CityModule;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod("drcity")
public final class Standalone {
    public Standalone() {
        CityModule.register(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
