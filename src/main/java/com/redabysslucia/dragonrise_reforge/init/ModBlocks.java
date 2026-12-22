package com.redabysslucia.dragonrise_reforge.init;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.block.HelmetWreathBlock;
import com.redabysslucia.dragonrise_reforge.block.TrophyBlock;
import com.redabysslucia.dragonrise_reforge.sensor.EntitySensorBlock;
import com.redabysslucia.dragonrise_reforge.sensor.EntitySensorBlockEntity;
import com.redabysslucia.dragonrise_reforge.spawner.ScriptSpawnerBlock;
import com.redabysslucia.dragonrise_reforge.spawner.ScriptSpawnerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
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

    public static final RegistryObject<Block> SCRIPT_ENTITY_SPAWNER =
            REGISTRY.register("script_entity_spawner", () -> new ScriptSpawnerBlock(false));
    public static final RegistryObject<Block> SCRIPT_VEHICLE_SPAWNER =
            REGISTRY.register("script_vehicle_spawner", () -> new ScriptSpawnerBlock(true));
    public static final RegistryObject<Block> ENTITY_SENSOR =
            REGISTRY.register("entity_sensor", EntitySensorBlock::new);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, Dragonrise_reforge.MODID);
    public static final RegistryObject<BlockEntityType<ScriptSpawnerBlockEntity>> SCRIPT_SPAWNER =
            BLOCK_ENTITIES.register("script_spawner", () -> BlockEntityType.Builder.of(ScriptSpawnerBlockEntity::new,
                    SCRIPT_ENTITY_SPAWNER.get(), SCRIPT_VEHICLE_SPAWNER.get()).build(null));

    public static final RegistryObject<BlockEntityType<EntitySensorBlockEntity>> ENTITY_SENSOR_TYPE =
            BLOCK_ENTITIES.register("entity_sensor", () -> BlockEntityType.Builder.of(EntitySensorBlockEntity::new,
                    ENTITY_SENSOR.get()).build(null));

    private ModBlocks() {}
}
