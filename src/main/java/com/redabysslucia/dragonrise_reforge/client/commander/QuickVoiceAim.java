package com.redabysslucia.dragonrise_reforge.client.commander;

import com.redabysslucia.dragonrise_reforge.commander.CommanderVoicePhrase;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 快捷口令要报的两个数：<b>方位角</b>和<b>准星离玩家的距离</b>。
 *
 * <p>原版（ywzj_redhammer）这两项借的是 ywzj_vehicle 的 {@code VectorUtil#hitPosition} 与
 * {@code LocalVehiclePlayer#renderDistance}。本项目没有那个前置，改用原版 API 实现，口径保持一致：</p>
 * <ul>
 *   <li><b>方位角</b>：取相机的世界偏航，折算到 0-359。原点<b>正南</b>（MC 偏航 0 = +Z）、
 *       <b>向右转为正</b>，便于逐位念成三位数字。</li>
 *   <li><b>准星距离</b>：从相机沿视线打一条射线（{@link net.minecraft.world.entity.Entity#pick}），
 *       命中方块/实体就取落点、打空就取最远点，再量"玩家 → 落点"的距离。</li>
 * </ul>
 */
public final class QuickVoiceAim {

    /** 射线最大长度（米），同时也是报距上限的来源 */
    private static final double MAX_REACH = 512.0D;

    private QuickVoiceAim() {
    }

    /**
     * 当前视线方向对应的方位角。
     *
     * @param minecraft 客户端
     * @return 0-359 度（正南 = 0，正西 = 90，正北 = 180，正东 = 270）
     */
    public static int bearing(Minecraft minecraft) {
        if (minecraft.player == null) {
            return 0;
        }
        Camera camera = minecraft.gameRenderer.getMainCamera();
        return CommanderVoicePhrase.normalizeBearing(Math.round(camera.getYRot()));
    }

    /**
     * 准星落点离玩家有多远。
     *
     * @param minecraft 客户端
     * @return 距离（米，取整）；没有世界时返回 0
     */
    public static int distance(Minecraft minecraft) {
        if (minecraft.player == null || minecraft.level == null) {
            return 0;
        }
        Camera camera = minecraft.gameRenderer.getMainCamera();
        Vec3 start = camera.getPosition();
        Vector3f look = camera.getLookVector();
        double reach = Math.min(MAX_REACH, CommanderVoicePhrase.MAX_DISTANCE_METERS);
        // 打空时的落点：视线终点
        Vec3 fallback = start.add(look.x * reach, look.y * reach, look.z * reach);
        HitResult hit = minecraft.player.pick(reach, 1.0F, false);
        Vec3 point = hit.getType() == HitResult.Type.MISS ? fallback : hit.getLocation();
        double distance = minecraft.player.position().distanceTo(point);
        if (!Double.isFinite(distance)) {
            return 0;
        }
        return (int) Math.round(Math.max(0.0D,
                Math.min(distance, CommanderVoicePhrase.MAX_DISTANCE_METERS)));
    }
}
