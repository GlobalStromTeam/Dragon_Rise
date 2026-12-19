package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.RCEntity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** DGSW MK L2 的机腹炮和瞄具共享 barrel 骨骼，0 号炮塔的水平行程锁定为零。 */
public class DgswMkL2Entity extends AbstractRemotePilotDrone {

    // ==================== 数据缺省值（JSON 里没写时用这些） ====================

    private static final float DEFAULT_MOUSE_TO_BARREL = 0.5f;
    private static final boolean DEFAULT_LOCK_BODY_PITCH = true;
    private static final boolean DEFAULT_CAMERA_FOLLOW_BARREL = true;
    private float dr$previousBarrelPitch;

    public DgswMkL2Entity(EntityType<? extends RCEntity> type, Level world) {
        super(type, world);
    }

    @Override
    protected EntityType<?> dr$containerType() {
        return ModEntities.DGSW_MK_L2.get();
    }

    // ==================== 数据读取 ====================

    // 数据块本身在基类 {@link AbstractRemotePilotDrone#dr$cfg()}（= computed().getEngineInfo()），
    // 数据包重载（{@code /reload} 或重新进世界）后立即生效，不用重启游戏。

    /** {@code EngineInfo.MouseToBarrel}，缺省 {@link #DEFAULT_MOUSE_TO_BARREL} */
    private float dr$mouseToBarrel() {
        return dr$float(this.dr$cfg(), "MouseToBarrel", DEFAULT_MOUSE_TO_BARREL);
    }

    /** {@code EngineInfo.LockBodyPitch}，缺省 {@link #DEFAULT_LOCK_BODY_PITCH} */
    private boolean dr$lockBodyPitch() {
        return dr$bool(this.dr$cfg(), "LockBodyPitch", DEFAULT_LOCK_BODY_PITCH);
    }

    /** {@code EngineInfo.CameraFollowBarrel}，缺省 {@link #DEFAULT_CAMERA_FOLLOW_BARREL} */
    private boolean dr$cameraFollowBarrel() {
        return dr$bool(this.dr$cfg(), "CameraFollowBarrel", DEFAULT_CAMERA_FOLLOW_BARREL);
    }

    // ==================== 俯仰轴：机体让给炮管 ====================

    /**
     * 官方四轴逻辑照跑；{@code LockBodyPitch = true}（默认）时把"鼠标上下 → 机体俯仰"
     * 换成"鼠标上下 → 炮管俯仰"。
     * <p>
     * {@link RCEntity#travel()} 里改机体俯仰的只有一句
     * {@code this.xRot = (this.xRot + 0.5f * mouseMoveSpeedY).coerceIn(-10f, 90f)}，
     * 所以先记下进入本方法时的机体俯仰，等 {@code super.travel()} 跑完再写回去 ——
     * 机体保持水平，其余（左右转向、升降、碰撞、水面扣血）全是官方原样。
     * <p>
     * 注意：两侧都要跑（客户端靠本地复算得到同样的 {@code turretXRot}，
     * 与服务端经 additionalData 同步下来的值一致，开火方向不会漂）。
     */
    @Override
    public void travel() {
        if (!this.dr$lockBodyPitch()) {
            // 数据要求"跟官方无人机一样"：机体照旧跟鼠标抬头低头，炮管不吃鼠标输入
            super.travel();
            return;
        }

        float bodyPitch = this.getXRot();
        super.travel();     // 官方无人机：鼠标转向 / 升降 / 倾斜推进 / 碰撞
        this.setXRot(bodyPitch);        // 机体不跟着鼠标抬头低头
        this.dr$aimBarrelByMouse();     // 鼠标上下改去推炮管
    }

    /**
     * 鼠标上下 → 炮管俯仰。
     * <p>
     * {@code mouseMoveSpeedY} 是 SBW 的同步量（{@code MOUSE_SPEED_Y}，每 tick ×0.95 衰减），
     * <b>正值 = 鼠标下移</b>；{@code turretXRot} 同样是"正 = 低头"，所以直接相加，符号不用翻。
     * <p>
     * 三个数全部来自数据，Java 里不写死：
     * <ul>
     *   <li>系数 {@code EngineInfo.MouseToBarrel}（缺省 0.5）；</li>
     *   <li>每 tick 增量上限 {@code Turrets[0].TurnSpeed[0]}（本机 6°/tick），防止甩鼠标把炮管甩飞；</li>
     *   <li>可用区间 {@code [-BarrelPitchRange[1], -BarrelPitchRange[0]]}
     *       （{@code [-60, 0]} → {@code [0, 60]}）：上界 0 就是仰角 0，鼠标往上推炮管停在水平线。</li>
     * </ul>
     */
    private void dr$aimBarrelByMouse() {
        float mouseY = this.getMouseMoveSpeedY();
        if (mouseY == 0f) {
            return;
        }
        var turret = getTurret(0);
        if (turret == null) return;
        float upLimit = -turret.getDef().getBarrelPitchRange().y;      // 仰角上限：数据 MaxPitch = 0  → 0
        float downLimit = -turret.getDef().getBarrelPitchRange().x;    // 俯角上限：数据 MinPitch = -60 → 60
        float turnSpeed = turret.getDef().getTurnSpeed().x;   // 数据 Turrets[0].TurnSpeed[0]    = 6°/tick

        float delta = Mth.clamp(this.dr$mouseToBarrel() * mouseY, -turnSpeed, turnSpeed);
        this.setTurretPitch(0, Mth.clamp(this.getTurretPitch(0) + delta, upLimit, downLimit));
    }

    /**
     * 兜底限位：把 {@code turretXRot} 夹进数据区间（防止外部写入越界，
     * 例如控制台的 {@code /data} 指令或以后改动数据）。不改变瞄准方向，只夹范围。
     */
    @Override
    public void baseTick() {
        this.dr$previousBarrelPitch = this.getTurretPitch(0);
        super.baseTick();
        if (!this.level().isClientSide()) {
            var turret = getTurret(0);
            if (turret == null) return;
            float upLimit = -turret.getDef().getBarrelPitchRange().y;
            float downLimit = -turret.getDef().getBarrelPitchRange().x;
            float clamped = Mth.clamp(this.getTurretPitch(0), upLimit, downLimit);
            if (clamped != this.getTurretPitch(0)) {
                this.setTurretPitch(0, clamped);
            }
        }
    }

    // ==================== 遥控相机 ====================

    /**
     * 遥控第一人称相机：机位取座位数据的 {@code CameraPos}
     * （本机的镜头定位骨骼挂在 barrel 下，随炮管俯仰），
     * 而不是 {@link RCEntity} 默认的"机体后方 2 格"追尾位 ——
     * 本机机身 5 格见方，追尾位会贴在尾撑上，且机腹机炮完全看不到。
     * <p>
     * 第三人称 / 缩放仍然走父类（官方追尾视角），与双尾蝎的处理保持一致。
     */
    @Override
    public Vec3 getCameraPosition(float partialTicks, Player player, boolean zoom, boolean isFirstPerson) {
        if (isFirstPerson && player != null) {
            Vec3 seatCam = this.getCameraPos(player, partialTicks);
            if (seatCam != null) {
                return seatCam;
            }
        }
        return super.getCameraPosition(partialTicks, player, zoom, isFirstPerson);
    }

    /** 只有遥控视线叠加炮管角，避免把这部分角度再传给机身和物理系统。 */
    @Override
    public float dr$cameraPitch(float partialTicks) {
        float barrel = dr$cameraFollowBarrel()
                ? Mth.lerp(partialTicks, dr$previousBarrelPitch, getTurretPitch(0)) : 0f;
        return super.dr$cameraPitch(partialTicks) + barrel;
    }

    // ==================== 出膛点诊断 ====================

    /** 上一次开火日志的 tick（限流：连发时别刷屏） */
    private int dr$lastShotLogTick = -100;

    /**
     * 开火时把"出膛点 / 相机 / 两者差"打出来（仅服务端，每 5 tick 最多一条）。
     * <p>
     * 覆盖的是 {@code VehicleFireMessage} 走的那个重载（{@code weaponName == null}）。
     * 想知道弹到底从哪冒出来、和相机差多少，看日志里这一行就够了：
     * <pre>
     * [DR-SHOT] 出膛点=(x,y,z) 相机=(x,y,z) 出膛-相机=(dx,dy,dz) 距离=d 方向=(x,y,z) 俯角=r
     * </pre>
     * 进游戏试射，对着 {@code Weapons.Cannon.ShootPos.Positions} 改数字即可。
     */
    @Override
    public void vehicleShoot(net.minecraft.world.entity.LivingEntity living, java.util.UUID uuid, Vec3 targetPos) {
        if (!this.level().isClientSide() && this.tickCount - this.dr$lastShotLogTick >= 5) {
            this.dr$lastShotLogTick = this.tickCount;
            try {
                Vec3 world = this.getShootPos(living, 1f);
                Vec3 cam = living != null ? this.getCameraPos(living, 1f) : Vec3.ZERO;
                Vec3 diff = world.subtract(cam);
                Vec3 dir = this.getShootVec(living, 1f);
                double along = diff.dot(dir);
                double lateral = Math.sqrt(Math.max(0.0, diff.lengthSqr() - along * along));
                com.redabysslucia.dragonrise_reforge.Dragonrise_reforge.LOGGER.info(
                        "[DR-SHOT] 出膛点=({}, {}, {}) 相机=({}, {}, {}) 出膛-相机=({}, {}, {}) 距离={} 方向=({}, {}, {}) 沿炮轴={} 横向偏差={} turretXRot={}",
                        f3(world.x), f3(world.y), f3(world.z),
                        f3(cam.x), f3(cam.y), f3(cam.z),
                        f3(diff.x), f3(diff.y), f3(diff.z), f3(diff.length()),
                        f3(dir.x), f3(dir.y), f3(dir.z),
                        f3(along), f3(lateral), f3(this.getTurretPitch(0)));
            } catch (Throwable t) {
                com.redabysslucia.dragonrise_reforge.Dragonrise_reforge.LOGGER.info("[DR-SHOT] 诊断打印失败: {}", t.toString());
            }
        }
        super.vehicleShoot(living, uuid, targetPos);
    }

    private static String f3(double v) {
        return String.format(java.util.Locale.ROOT, "%.3f", v);
    }
}
