package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.entity.vehicle.utils.VehicleDismountUtils;
import com.atsuishio.superbwarfare.entity.vehicle.utils.VehicleObbSpace;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public abstract class MerkavaEntity extends VehicleEntity {
    protected MerkavaEntity(EntityType<? extends MerkavaEntity> type, Level world) {
        super(type, world);
    }

    @Override
    public Vec3 getDismountLocationForIndex(LivingEntity passenger, int index) {
        // 主炮向后俯压时，SBW 会接受炮管下的趴姿。先试尾门两侧能站立的位置。
        var seat = getSeat(index);
        var exit = seat == null ? null : seat.getDismountInfo();
        if (exit != null && "dismount_rear".equals(exit.getPosition())) {
            var rear = getBonePosition(exit.getPosition(), 1f);
            if (rear != null && VehicleObbSpace.intersectsPoseBlocker(getOBBs(),
                    passenger.getLocalBoundsForPose(Pose.STANDING).move(rear))) {
                var right = getRightVec(1f);
                for (var side : new Vec3[]{rear.add(right), rear.subtract(right)}) {
                    var placement = VehicleDismountUtils.findSafePlacement(this, passenger, side);
                    if (placement != null && placement.getPose() == Pose.STANDING
                            && placement.getPosition().distanceToSqr(side) < 1.0) {
                        passenger.setPose(Pose.STANDING);
                        return placement.getPosition();
                    }
                }
            }
        }
        return super.getDismountLocationForIndex(passenger, index);
    }
}
