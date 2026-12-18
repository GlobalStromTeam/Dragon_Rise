package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.RCEntity;
import com.atsuishio.superbwarfare.init.ModTags;
import com.atsuishio.superbwarfare.item.container.ContainerBlockItem;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import kotlinx.serialization.json.JsonElement;
import kotlinx.serialization.json.JsonObject;
import kotlinx.serialization.json.JsonPrimitive;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * DragonRise remote-piloted aircraft/UCAV base (Shuangweixie, DGSW MK L2, etc.).
 * Adapted to SBW 0.8.10's native {@link RCEntity} + {@code RemoteControl} system.
 */
public abstract class AbstractRemotePilotDrone extends RCEntity {

    public static final String DR_REMOTE_SEAT = "DrRemoteSeat";

    protected AbstractRemotePilotDrone(EntityType<? extends RCEntity> type, Level world) {
        super(type, world);
    }

    protected abstract EntityType<?> dr$containerType();

    @Override
    public boolean shouldSendHitSounds() {
        return true;
    }

    @Override
    public boolean changeSeat(Entity entity, int index) {
        return super.changeSeat(entity, index);
    }

    public int dr$remoteSeat(Player player) {
        if (player == null || player.getVehicle() != this) {
            return -1;
        }
        return this.getSeatIndex(player);
    }

    public int dr$switchRemoteSeat(Player player, int index) {
        int current = this.dr$remoteSeat(player);
        if (current < 0) return current;
        if (index < 0 || index >= Math.max(1, this.getMaxPassengers()) || index == current) {
            return current;
        }
        if (this.boardSeat(player, index)) {
            return index;
        }
        return current;
    }

    public Player getController() {
        Entity first = this.getFirstPassenger();
        return first instanceof Player p ? p : null;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        // Shift + crowbar = recycle into container item
        if (player.isShiftKeyDown() && stack.is(ModTags.Items.TOOLS_CROWBAR)) {
            if (!this.level().isClientSide()) {
                Dragonrise_reforge.LOGGER.info("[DR-CONTAINER] 撬棍回收 {}", this.getStringUUID());
                this.dr$recycle(player);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide());
        }

        return super.interact(player, hand);
    }

    private void dr$recycle(Player player) {
        ItemHandlerHelper.giveItemToPlayer(player, ContainerBlockItem.createInstance(this.dr$containerType()));
        this.discard();
    }

    @Override
    public ItemStack getPickResult() {
        return ContainerBlockItem.createInstance(this.dr$containerType());
    }

    public float dr$cameraYaw(float partialTicks) {
        return this.getYaw(partialTicks);
    }

    public float dr$cameraPitch(float partialTicks) {
        return this.getPitch(partialTicks);
    }

    protected JsonObject dr$cfg() {
        return this.computed().getEngineInfo();
    }

    public boolean dr$thirdPersonHud() {
        return dr$bool(this.dr$cfg(), "ThirdPersonHud", false);
    }

    protected static float dr$float(JsonObject cfg, String key, float fallback) {
        if (cfg == null) return fallback;
        JsonElement el = cfg.get(key);
        if (el instanceof JsonPrimitive prim) {
            try {
                return Float.parseFloat(prim.getContent());
            } catch (Exception ignored) {
            }
        }
        return fallback;
    }

    protected static boolean dr$bool(JsonObject cfg, String key, boolean fallback) {
        if (cfg == null) return fallback;
        JsonElement el = cfg.get(key);
        if (el instanceof JsonPrimitive prim) {
            try {
                return Boolean.parseBoolean(prim.getContent());
            } catch (Exception ignored) {
            }
        }
        return fallback;
    }

    protected static double dr$double(JsonObject cfg, String key, double fallback) {
        if (cfg == null) return fallback;
        JsonElement el = cfg.get(key);
        if (el instanceof JsonPrimitive prim) {
            try {
                return Double.parseDouble(prim.getContent());
            } catch (Exception ignored) {
            }
        }
        return fallback;
    }
}
