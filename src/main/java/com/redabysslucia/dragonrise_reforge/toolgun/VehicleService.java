package com.redabysslucia.dragonrise_reforge.toolgun;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.redabysslucia.dragonrise_reforge.command.BattleCommand;
import com.redabysslucia.dragonrise_reforge.entities.*;
import com.redabysslucia.dragonrise_reforge.powertrain.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.List;

/** Server-only actions. Never pass an arbitrary entity ID to the removal operation. */
public final class VehicleService {
    private VehicleService() {}
    public static String crewType(VehicleEntity v) {
        if (BattleOrders.supportsCrew(v,true)) return "维和乘员";
        if (BattleOrders.supportsCrew(v,false)) return "敌对乘员";
        return "无原生乘员方案";
    }

    static String execute(VehicleEntity v, ToolPackets.Action action) {
        if (v.isWreck() || v.getHealth()<=0) return "残骸无法维护";
        if (action==ToolPackets.Action.REPAIR) {
            boolean onFire=v.isOnFire();
            v.clearFire();
            return BattleCommand.repair(v) || onFire?"已恢复车体、轮组、引擎及炮塔":"车体和部件完好";
        }
        if (v.getLocked()) return "载具已锁定";
        if (v.isPassenger() || v.isTowingAny() || !v.getTowedByUUID().isBlank()) return "请先解除搭载或牵引";
        var physics=VehiclePhysics.INSTANCE;
        if (physics.supportsPhysics(v) && !physics.hasBody(v)) return "等待物理车体就绪";
        Vec3 spin=physics.currentAngularVelocity(v);
        if (!(physics.worldVelocityMps(v).lengthSqr()<.25) || spin!=null && !(spin.lengthSqr()<.04))
            return "请先停车并等待车体静止";
        if (action==ToolPackets.Action.CLEAR_CREW) {
            int removed=0;
            for (var e:List.copyOf(v.getPassengers())) {
                if (e instanceof Player || !(e instanceof ArmedNpc) || e.isVehicle() || e.getVehicle()!=v) continue;
                e.stopRiding();
                if (!e.isPassenger()) { e.discard();removed++; }
            }
            return removed==0?"没有可清空的战斗乘员":"已清空 "+removed+" 名 NPC，保留玩家";
        }
        if (!v.getPassengers().isEmpty()) return "请先让所有乘员下车";
        if (action==ToolPackets.Action.CREW) {
            boolean friendly=BattleOrders.supportsCrew(v,true);
            if (!friendly && !BattleOrders.supportsCrew(v,false)) return "此车型无原生乘员方案";
            return BattleOrders.crew(v,friendly)?"已编入 "+v.getPassengers().size()+" 名"+crewType(v):"原生乘员编组失败";
        }
        if (action!=ToolPackets.Action.UPRIGHT || !AdvancedDriving.ground(v)) return "不支持翻正";
        var rotation=physics.currentRotation(v);
        if (rotation==null || !rotation.isFinite()) return "物理姿态无效";
        if (rotation.transformPositiveY(new Vector3f()).y>.85) return "车体已正立";
        var level=(ServerLevel)v.level();
        var start=v.position().add(0,.5,0);
        var hit=level.clip(new ClipContext(start,start.add(0,-6,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,v));
        if (hit.getType()!=HitResult.Type.BLOCK || hit.getDirection()!=net.minecraft.core.Direction.UP) return "下方没有安全支撑面";
        var dest=new Vec3(v.getX(),hit.getLocation().y+.12,v.getZ());
        var yaw=new Quaternionf().rotationY((float)Math.toRadians(-v.getYRot()));
        var correction=new Quaternionf(yaw).mul(new Quaternionf(rotation).invert());
        AABB volume=new AABB(dest,dest.add(0,v.getBbHeight(),0)).inflate(v.getBbWidth()*.5,0,v.getBbWidth()*.5);
        for (var box:v.getOBBs()) for (var corner:box.getVertices()) {
            var r=correction.transform(new Vector3f((float)(corner.x-v.getX()),(float)(corner.y-v.getY()),(float)(corner.z-v.getZ())));
            if (!r.isFinite()) return "车体包围盒无效";
            Vec3 p=dest.add(r.x,r.y,r.z);
            volume=volume.minmax(new AABB(p,p));
        }
        volume=volume.inflate(.12,.03,.12);
        if (volume.getSize()>48 || volume.maxY>=level.getMaxBuildHeight() || volume.minY<level.getMinBuildHeight()
                || !level.getWorldBorder().isWithinBounds(volume.minX,volume.minZ)
                || !level.getWorldBorder().isWithinBounds(volume.maxX,volume.maxZ)
                || !level.hasChunksAt(BlockPos.containing(volume.minX,volume.minY,volume.minZ),BlockPos.containing(volume.maxX,volume.maxY,volume.maxZ))
                || !level.noCollision(v,volume) || !level.getEntities(v,volume,e->e.isAlive()&&!e.isSpectator()).isEmpty())
            return "目标位置有遮挡、其他实体或未加载区块";
        // Avoid balancing the upright chassis on a single pillar or the edge of a drop.
        double half=Math.max(.35,Math.min(3,v.getBbWidth()*.32));
        for(int side:new int[]{-1,1}) for(int end:new int[]{-1,1}) {
            var offset=yaw.transform(new Vector3f((float)(side*half),0,(float)(end*half)));
            var foot=dest.add(offset.x,.25,offset.z);
            var support=level.clip(new ClipContext(foot,foot.add(0,-1,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,v));
            if(support.getType()!=HitResult.Type.BLOCK || support.getDirection()!=net.minecraft.core.Direction.UP)
                return "车底边缘缺少支撑，请移到平地";
        }
        physics.releaseEntity(v);
        GroundDrive.unbind(v);
        v.setPhysicsRotation(null);v.setPhysicsRotationO(null);
        v.setDeltaMovement(Vec3.ZERO);
        v.setBodyRotationDirect(yaw);
        v.setXRot(0);v.setRoll(0);v.setPrevRoll(0);
        v.setPos(dest.x,dest.y,dest.z);
        v.fallDistance=0; v.hurtMarked=true;
        return "已翻正，正在重新装配车体";
    }
}
