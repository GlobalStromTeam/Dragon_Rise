package com.redabysslucia.dragonrise_reforge.config;

import net.minecraftforge.common.ForgeConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/**
 * 模组配置：客户端一份、服务端一份。
 *
 * <p><b>客户端</b>（{@code config/dragonrise_reforge-client.toml}）：驾驶偏好与载具夜视颜色。
 *
 * <p><b>服务端</b>（{@code <世界>/serverconfig/dragonrise_reforge-server.toml}）：
 * 管理员可以强制所有人开或关。优先级：
 * <pre>
 *   服务端 FORCE_ON  → 强制开（客户端配置被忽略）
 *   服务端 FORCE_OFF → 强制关（客户端配置被忽略）
 *   服务端 AUTO      → 听客户端配置（默认）
 * </pre>
 */
public final class DragonriseConfig {

    private DragonriseConfig() {
    }

    /** 服务端对高级模式的态度。 */
    public enum AdvancedModePolicy {
        /** 由玩家自己的客户端配置决定 */
        AUTO,
        /** 强制开启高级模式，客户端无法关闭 */
        FORCE_ON,
        /** 强制开启进阶模式（换挡更严、会磨损发动机），客户端无法关闭 */
        FORCE_HARDCORE,
        /** 强制关闭，客户端无法开启 */
        FORCE_OFF
    }

    /** 服务端对转向设置的态度。 */
    public enum SteerModePolicy {
        /** 听玩家自己的客户端设置 */
        CLIENT,
        /** 强制普通舵角（原版 0.6 rad，不做高速限制） */
        FORCE_NORMAL,
        /** 强制高速转向限制（轮式载具高速舵角收窄） */
        FORCE_ADVANCED
    }

    // ------------------------------------------------------------------ 客户端

    public enum NightVisionColor {
        GREEN, BLUE, BLACK_WHITE, RED
    }

    public static final class Client {
        /** 是否启用载具操作高级模式（手动换挡） */
        public final ForgeConfigSpec.BooleanValue advancedDriving;
        /** 是否启用进阶模式（更严的手动换挡 + 发动机磨损） */
        public final ForgeConfigSpec.BooleanValue hardcoreDriving;
        /** 高速转向限制：轮式载具跑高速时转向变钝 */
        public final ForgeConfigSpec.BooleanValue highSpeedSteerLimit;
        public final ForgeConfigSpec.EnumValue<NightVisionColor> nightVisionColor;

        private Client(ForgeConfigSpec.Builder builder) {
            builder.comment(
                    "客户端配置",
                    "高级和进阶驾驶时，MT 用 Shift 升挡、Ctrl 降挡，AT 仍自动换挡。",
                    "仅 MT 会覆盖 SBW 原版的 Ctrl 加力与 sbw_addition 的 Shift 慢速模式。"
            ).push("driving");
            this.advancedDriving = builder
                    .comment("启用载具操作高级模式（MT 手动换挡）")
                    .define("advancedDriving", false);
            this.hardcoreDriving = builder
                    .comment("启用进阶模式（需要先开启高级模式），MT 熄火线更高，",
                            "熄火与非最大挡位长时间高转都会磨损发动机部位")
                    .define("hardcoreDriving", false);
            this.highSpeedSteerLimit = builder
                    .comment("高速转向限制：轮式载具在高车速时转向幅度收窄（防高速甩尾 / 翻车）。",
                            "思路同 1.21.1 桑塔纳的高速转向限制，对所有 Wheel 载具生效")
                    .define("highSpeedSteerLimit", false);
            builder.pop();

            builder.push("vehicle");
            this.nightVisionColor = builder
                    .comment("头戴和载具夜视颜色（默认按 J 开关）：GREEN 绿色、BLUE 蓝色、BLACK_WHITE 黑白、RED 红色。")
                    .defineEnum("nightVisionColor", NightVisionColor.GREEN);
            builder.pop();
        }
    }

    // ------------------------------------------------------------------ 服务端

    public static final class Server {
        /** 换挡模式策略 */
        public final ForgeConfigSpec.EnumValue<AdvancedModePolicy> advancedModePolicy;
        /** 转向设置策略 */
        public final ForgeConfigSpec.EnumValue<SteerModePolicy> steerModePolicy;

        private Server(ForgeConfigSpec.Builder builder) {
            builder.comment(
                    "服务端配置",
                    "advancedModePolicy = AUTO / FORCE_ON / FORCE_OFF",
                    "FORCE_ON / FORCE_OFF 会覆盖所有玩家自己的客户端设置。"
            ).push("driving");
            this.advancedModePolicy = builder
                    .comment("换挡模式策略：AUTO 听客户端，FORCE_ON 强制高级，",
                            "FORCE_HARDCORE 强制进阶，FORCE_OFF 强制关闭")
                    .defineEnum("advancedModePolicy", AdvancedModePolicy.AUTO);
            this.steerModePolicy = builder
                    .comment("转向设置策略：CLIENT 听客户端，FORCE_NORMAL 强制普通舵角，",
                            "FORCE_ADVANCED 强制高速转向限制（只影响轮式载具）")
                    .defineEnum("steerModePolicy", SteerModePolicy.CLIENT);
            builder.pop();
        }
    }

    public static final ForgeConfigSpec CLIENT_SPEC;
    public static final Client CLIENT;
    public static final ForgeConfigSpec SERVER_SPEC;
    public static final Server SERVER;

    static {
        Pair<Client, ForgeConfigSpec> client = new ForgeConfigSpec.Builder().configure(Client::new);
        CLIENT = client.getLeft();
        CLIENT_SPEC = client.getRight();

        Pair<Server, ForgeConfigSpec> server = new ForgeConfigSpec.Builder().configure(Server::new);
        SERVER = server.getLeft();
        SERVER_SPEC = server.getRight();
    }
}
