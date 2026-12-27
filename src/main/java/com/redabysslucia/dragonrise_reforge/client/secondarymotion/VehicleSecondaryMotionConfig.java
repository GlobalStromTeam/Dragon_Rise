package com.redabysslucia.dragonrise_reforge.client.secondarymotion;

import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.List;

/**
 * 载具客户端二级骨骼物理配置（数据驱动，支持 F3+T 资源热重载）。
 * 文件路径：assets/<namespace>/vehicle_secondary_motion/<vehicle_path>.json
 */
public class VehicleSecondaryMotionConfig {

    @SerializedName("maxDistance")
    public float maxDistance = 96.0f;

    @SerializedName("bones")
    public List<MotionEntry> bones = new ArrayList<>();

    public static class MotionEntry {
        /** 单根骨骼名（与 chain 二选一）。 */
        @SerializedName("bone")
        public String bone;

        /** 多节父子骨链（从根到梢，按相位延迟传递波浪/鞭打）。 */
        @SerializedName("chain")
        public List<String> chain;

        /**
         * 物理模式：
         * - "pendulum"：悬挂摆件（背包、水壶等）
         * - "rattle"：固定颠簸微振件（箱子、工具盒等）
         * - "whip"：柔性鞭状杆（无线电天线等）
         * - "cloth"：柔性伪装网/帘布（风压 + 多频行波抖动 + 炮口冲击波）
         */
        @SerializedName("type")
        public String type = "pendulum";

        /** 是否挂载在炮塔上（自动叠加炮塔转动惯性与炮塔局部坐标系；null 时自动沿父链检测 turret）。 */
        @SerializedName("mountedOnTurret")
        public Boolean mountedOnTurret;

        /** 弹簧刚度（rad/s^2 量级，越大越硬、回弹越快）。 */
        @SerializedName("stiffness")
        public Float stiffness;

        /** 阻尼比（0.1=多晃几次，0.5=柔和收敛，1.0=临界阻尼不振荡）。 */
        @SerializedName("damping")
        public Float damping;

        /** 惯性灵敏度倍率（响应加减速、转向、颠簸的力度）。 */
        @SerializedName("inertia")
        public float inertia = 1.0f;

        /** 重力下垂耦合强度（车体爬坡/侧倾时挂件向重力方向偏垂的程度）。 */
        @SerializedName("gravity")
        public Float gravity;

        /** 相对风速灵敏度（cloth/whip 随车速 v^2 迎风偏转与起伏强度）。 */
        @SerializedName("windSensitivity")
        public float windSensitivity = 1.0f;

        /** 迎风抖动基础频率（Hz，随车速线性提高）。 */
        @SerializedName("flutterFreq")
        public float flutterFreq = 5.5f;

        /** 高速时的最大抖动振幅（度）。 */
        @SerializedName("flutterAmp")
        public float flutterAmp = 7.5f;

        /** 停车静置时的微风轻拂振幅（度）。 */
        @SerializedName("idleWindAmp")
        public float idleWindAmp = 1.4f;

        /** 主炮开火后坐对挂件/天线的瞬时冲击（度/秒）。 */
        @SerializedName("recoilKick")
        public float recoilKick = 1.5f;

        /** 主炮开火气浪对伪装网/帘布的外掀角度（度）。 */
        @SerializedName("recoilBlast")
        public float recoilBlast = 14.0f;

        /** rattle 模式颠簸/开火时的最大竖直微跳（模型像素，16px = 1m）。 */
        @SerializedName("bouncePixels")
        public float bouncePixels = 0.0f;

        /**
         * cloth 模式外掀主轴与方向（父骨骼坐标系：+X=右, +Y=上, +Z=后）：
         * - "roll-"：左侧垂帘向外掀（绕 +Z 负转）
         * - "roll+"：右侧垂帘向外掀（绕 +Z 正转）
         * - "pitch+"：前侧垂帘向外/向前掀（绕 +X 正转）
         * - "pitch-"：后侧垂帘向后掀（绕 +X 负转）
         * - "none"：无偏置
         */
        @SerializedName("outwardAxis")
        public String outwardAxis = "none";

        /** 绕父级 +X 轴角度限位 [minDeg, maxDeg]（不对称限位防穿模）。 */
        @SerializedName("pitchLimit")
        public float[] pitchLimit;

        /** 绕父级 +Z 轴角度限位 [minDeg, maxDeg]（不对称限位防穿模）。 */
        @SerializedName("rollLimit")
        public float[] rollLimit;

        /** 初始相位偏移（弧度），用于相邻伪装网片形成连续行波。 */
        @SerializedName("phaseOffset")
        public float phaseOffset = 0.0f;

        /** 多节骨链每节之间的相位延迟（弧度）。 */
        @SerializedName("chainPhaseLag")
        public float chainPhaseLag = 0.75f;

        /** 多节骨链逐节振幅增益系数（>1 表示越靠末端摆幅越大）。 */
        @SerializedName("chainAmpScale")
        public float chainAmpScale = 1.25f;

        public List<String> resolvedBones() {
            if (chain != null && !chain.isEmpty()) {
                return chain;
            }
            if (bone != null && !bone.isBlank()) {
                return List.of(bone);
            }
            return List.of();
        }

        public float resolvedStiffness() {
            if (stiffness != null) return stiffness;
            return switch (type == null ? "" : type.toLowerCase()) {
                case "rattle" -> 185.0f;
                case "whip" -> 52.0f;
                case "cloth" -> 68.0f;
                default -> 42.0f;
            };
        }

        public float resolvedDamping() {
            if (damping != null) return damping;
            return switch (type == null ? "" : type.toLowerCase()) {
                case "rattle" -> 0.42f;
                case "whip" -> 0.14f;
                case "cloth" -> 0.30f;
                default -> 0.24f;
            };
        }

        public float resolvedGravity() {
            if (gravity != null) return gravity;
            return switch (type == null ? "" : type.toLowerCase()) {
                case "rattle", "whip" -> 0.0f;
                case "cloth" -> 0.25f;
                default -> 0.60f;
            };
        }
    }
}
