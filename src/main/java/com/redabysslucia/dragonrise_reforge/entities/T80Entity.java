package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.ParticleTool;
import com.redabysslucia.dragonrise_reforge.utils.GeoBasedParticleUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * T-80。座位 HUD 覆盖贴图已经搬到数据包：
 * {@code data/dragonrise_reforge/sbw/vehicles/t80.json} 的 {@code Seats[i].OverlayTexture}
 * （1 号位 {@code testcroos1.png}，2 号位 {@code testcroos2.png}）。
 */
@SuppressWarnings("removal")
public class T80Entity extends VehicleEntity {

	public T80Entity(EntityType<?> pEntityType, Level pLevel) {
		super(pEntityType, pLevel);
	}


	@Override
	public void vehicleShoot(LivingEntity living, UUID uuid, Vec3 targetPos) {
		if (living != null) {
			Level level = living.level();
			if (level instanceof ServerLevel && living == getFirstPassenger() && getWeaponIndex(0) == 0) {
				ParticleTool.spawnBigCannonMuzzleParticles(getShootVec(living, 1f), getShootPos(living, 1f), (ServerLevel) level, this);
			}
		}
		super.vehicleShoot(living, uuid, targetPos);
	}

	@Override
	public void tick() {
		super.tick();
		if (tickCount % 1 == 0 && hasPlayerOperator()) {
			GeoBasedParticleUtil.spawnParticlesFromManualPosition(this, 0, 21.4995, 64.7884);
		}
	}

	/**
	 * 检查是否有玩家在操作车辆
	 * @return 如果有玩家在操作返回true，否则返回false
	 */
	private boolean hasPlayerOperator() {
		// 检查是否有乘客
		if (!this.getPassengers().isEmpty()) {
			// 检查第一个乘客是否是玩家
			return this.getPassengers().get(0) instanceof net.minecraft.world.entity.player.Player;
		}
		return false;
	}
}
