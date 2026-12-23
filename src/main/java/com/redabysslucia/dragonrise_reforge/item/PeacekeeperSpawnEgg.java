package com.redabysslucia.dragonrise_reforge.item;

import com.redabysslucia.dragonrise_reforge.entities.PeacekeeperEntity.Uniform;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import com.redabysslucia.dragonrise_reforge.init.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraftforge.common.ForgeSpawnEggItem;

import java.util.List;

/** Same four variants per region as the three peacekeepers_* squad functions. */
public final class PeacekeeperSpawnEgg extends ForgeSpawnEggItem {
    private static final List<Uniform> EUROPE = List.of(Uniform.FRANCE, Uniform.FRANCE_UNHELMETED,
            Uniform.ITALY, Uniform.ITALY_UNHELMETED);
    private static final List<Uniform> ASIA = List.of(Uniform.CHINA, Uniform.CHINA_UNHELMETED,
            Uniform.INDONESIA, Uniform.INDONESIA_UNHELMETED);
    private static final List<Uniform> AFRICA = List.of(Uniform.NEPAL, Uniform.NEPAL_UNHELMETED,
            Uniform.GHANA, Uniform.GHANA_UNHELMETED);

    public PeacekeeperSpawnEgg() {
        super(ModEntities.PEACEKEEPERS.get(Uniform.CHINA), 0x687149, 0x48ADE5, new Properties());
    }

    public static List<Uniform> pool(Holder<Biome> biome) {
        if (biome.is(BiomeTags.IS_SAVANNA) || biome.is(BiomeTags.IS_BADLANDS)) return AFRICA;
        if (biome.is(Biomes.DESERT) || biome.is(BiomeTags.IS_JUNGLE) || biome.is(Biomes.MANGROVE_SWAMP)) return ASIA;
        return EUROPE;
    }

    // Delegate to the exact original type. This preserves spawn-egg NBT, spawner setup and item consumption.
    private static SpawnEggItem at(Level level, BlockPos pos) {
        var uniforms = pool(level.getBiome(pos));
        var uniform = uniforms.get(level.random.nextInt(uniforms.size()));
        return (SpawnEggItem) ModItems.PEACEKEEPER_EGGS.get(uniform).get();
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        if (level.isClientSide) return InteractionResult.SUCCESS;
        var pos = context.getClickedPos();
        if (!(level.getBlockEntity(pos) instanceof SpawnerBlockEntity)
                && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty())
            pos = pos.relative(context.getClickedFace());
        return at(level, pos).useOn(context);
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) return super.use(level, player, hand);
        var hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        return at(level, hit.getBlockPos()).use(level, player, hand);
    }

    @Override protected DispenseItemBehavior createDispenseBehavior() {
        return (source, stack) -> {
            var face = source.getBlockState().getValue(DispenserBlock.FACING);
            var pos = source.getPos().relative(face);
            var level = source.getLevel();
            var type = at(level, pos).getType(stack.getTag());
            if (type.spawn(level, stack, null, pos, MobSpawnType.DISPENSER, face != Direction.UP, false) != null) {
                stack.shrink(1);
                level.gameEvent(GameEvent.ENTITY_PLACE, source.getPos(), GameEvent.Context.of(source.getBlockState()));
            }
            return stack;
        };
    }
}
