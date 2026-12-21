package com.redabysslucia.dragonrise_reforge.worldgen.city;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import java.util.Optional;

public final class CampStructure extends Structure {
    static final Codec<CampStructure> CODEC = RecordCodecBuilder.create(i -> i.group(
            settingsCodec(i), Codec.STRING.fieldOf("layout").forGetter(s -> s.name)
    ).apply(i, CampStructure::new));
    private final String name;

    private CampStructure(StructureSettings settings, String name) {
        super(settings);
        this.name = name;
    }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        return CampPlanner.atSite(c).filter(p -> name.equals(p.layout())).map(p -> {
            int x=p.site().getMiddleBlockX(), z=p.site().getMiddleBlockZ();
            return new GenerationStub(new BlockPos(x,p.ground()+1,z),
                    builder -> builder.addPiece(new CampPiece(p,x,z)));
        });
    }

    @Override public StructureType<?> type() { return CityModule.CAMP.get(); }
}
