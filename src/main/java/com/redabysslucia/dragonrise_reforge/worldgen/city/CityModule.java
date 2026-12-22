package com.redabysslucia.dragonrise_reforge.worldgen.city;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class CityModule {
    private static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, "drcity");
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, "drcity");
    static final RegistryObject<StructureType<CityStructure>> CITY = TYPES.register("city", () -> () -> CityStructure.CODEC);
    static final RegistryObject<StructurePieceType> DISTRICTS = PIECES.register("districts", () -> (StructurePieceType.ContextlessType) CityPiece::new);
    static final RegistryObject<StructureType<CampStructure>> CAMP = TYPES.register("camp", () -> () -> CampStructure.CODEC);
    static final RegistryObject<StructurePieceType> COMPOUND = PIECES.register("compound", () -> (StructurePieceType.ContextlessType) CampPiece::new);
    static final RegistryObject<StructureType<BaseStructure>> BASE = TYPES.register("abandoned_base", () -> () -> BaseStructure.CODEC);
    static final RegistryObject<StructureType<HideoutStructure>> HIDEOUT = TYPES.register("hideout", () -> () -> HideoutStructure.CODEC);
    static final RegistryObject<StructurePieceType> BASE_SECTION = PIECES.register("base_section", () -> (StructurePieceType.ContextlessType) BasePiece::new);

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        PIECES.register(bus);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(CityLocator::register);
    }
    private CityModule() {}
}
