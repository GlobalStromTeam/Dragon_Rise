package com.redabysslucia.dragonrise_reforge.init;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.block.HelmetWreathBlock;
import com.redabysslucia.dragonrise_reforge.block.TrophyBlock;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {
    public static final DeferredRegister<Block> REGISTRY =
            DeferredRegister.create(ForgeRegistries.BLOCKS, Dragonrise_reforge.MODID);
    public static final RegistryObject<Block> ACE_DRIVER_TROPHY =
            REGISTRY.register("ace_driver_trophy", () -> new TrophyBlock(MobEffects.REGENERATION));
    public static final RegistryObject<Block> DEFENDER_TROPHY =
            REGISTRY.register("defender_trophy", () -> new TrophyBlock(MobEffects.DAMAGE_RESISTANCE));
    public static final RegistryObject<Block> UN_HELMET_WREATH =
            REGISTRY.register("un_helmet_wreath", HelmetWreathBlock::new);

    private ModBlocks() {}
}
