package com.redabysslucia.dragonrise_reforge.worldgen.city;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/** Seven interchangeable lots on a shared road, gate and parade-ground plan. */
public final class BaseStructure extends Structure {
    static final Codec<BaseStructure> CODEC = RecordCodecBuilder.create(i -> i.group(
            settingsCodec(i), Codec.BOOL.fieldOf("desert").forGetter(s -> s.desert)
    ).apply(i, BaseStructure::new));
    private static final int[] PROBES = {0, -90, 90, -60, 60, -30, 30};
    private final boolean desert;

    private BaseStructure(StructureSettings settings, boolean desert) {
        super(settings);
        this.desert = desert;
    }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        int y = CampPlanner.survey(c, c.chunkPos(), PROBES, PROBES, 36, 21, 14);
        if (y == Integer.MIN_VALUE || CampPlanner.conflictsWithSettlement(c)) return Optional.empty();
        int x = c.chunkPos().getMiddleBlockX(), z = c.chunkPos().getMiddleBlockZ();
        return Optional.of(new GenerationStub(new BlockPos(x, y+1, z), builder -> {
            var random = c.random();
            Rotation turn = Rotation.getRandom(random);
            String style = desert ? "desert/" : "plains/";
            builder.addPiece(new BasePiece(style+"roads", x, y, z, turn));

            // Faces point to the internal ring road. The service wing stays together
            // and can move to either side of the compound, away from the dormitories.
            int service = random.nextBoolean() ? 1 : -1;
            boolean rearCommand = random.nextBoolean();
            // Dry sites favour the water tower. In the plains the fuel farm is
            // more common than the heating plant.
            boolean fuel = random.nextInt(3) < (desert ? 1 : 2);
            String[] lots = {
                    rearCommand ? "command" : "barracks", "signals", fuel ? "fuel" : "utility",
                    rearCommand ? "barracks" : "command", null, random.nextBoolean() ? "hangar" : "workshop",
                    random.nextBoolean() ? "range" : "clinic", null, "depot"
            };
            for (int i=0; i<lots.length; i++) {
                if (lots[i] == null) continue;
                int col = (i%3-1)*service, row = i/3-1;
                Rotation facing = row < 0 ? Rotation.NONE : row > 0 ? Rotation.CLOCKWISE_180
                        : col < 0 ? Rotation.COUNTERCLOCKWISE_90 : Rotation.CLOCKWISE_90;
                BlockPos offset = new BlockPos(col*57, 0, row*57).rotate(turn);
                builder.addPiece(new BasePiece(style+lots[i], x+offset.getX(), y, z+offset.getZ(), turn.getRotated(facing)));
            }
        }));
    }

    @Override public StructureType<?> type() { return CityModule.BASE.get(); }
}
