package com.redabysslucia.dragonrise_reforge.powertrain;

/**
 * 服务端加载、双端共用的动力与音效参数。保留协议 2 的字段名和旧落点参数。
 * 自动挡读取 SBW 物理变速箱，手动拖挡和磨损沿用逐挡参数。
 */
public record PowertrainSpec(
        float idleRpm,
        float maxRpm,
        int forwardGears,
        int reverseGears,
        float pitchIdle,
        float pitchMax,
        float throttleRpmBoost,
        float shiftDownRpm,
        float shiftDownRpmStep,
        float steerDroop,
        float steerSpeedFloor,
        String sound) {

    /** SBW 0.8.10 的目标速率单位为格/tick，新版刚体变速箱直接接收 m/s。 */
    public static final double RATE_TO_KMH = 20.0 * 3.6;

    /** 履带默认：1000~3000 转，6 前 1 倒，0.7~1.2 音高，音效 tank_engine_high */
    public static final PowertrainSpec TRACK = new PowertrainSpec(
            1000f, 3000f, 6, 1, 0.7f, 1.2f, 600f, 1500f, 225f, 0.35f, 0.25f,
            "dragonrise_reforge:tank_engine_high");

    /** 轮式默认：800~7000 转，5 前 1 倒，音高锚点同上；音效统一用 3057 这条循环 */
    public static final PowertrainSpec WHEEL = new PowertrainSpec(
            800f, 7000f, 5, 1, 0.7f, 1.2f, 600f, 1500f, 225f, 0.30f, 0.30f,
            "dragonrise_reforge:wheel_engine_3057");

    public PowertrainSpec {
        if (!(maxRpm > idleRpm)) {
            throw new IllegalArgumentException("max_rpm 必须大于 idle_rpm");
        }
        if (forwardGears < 1) {
            throw new IllegalArgumentException("forward_gears 至少为 1");
        }
        if (reverseGears < 0) {
            throw new IllegalArgumentException("reverse_gears 不能为负");
        }
        if (!(pitchMax > 0f) || !(pitchIdle > 0f)) {
            throw new IllegalArgumentException("音高必须为正数");
        }
        if (throttleRpmBoost < 0f) {
            throttleRpmBoost = 0f;
        }
        // 兼容原有数据包和协议中的落点参数。
        shiftDownRpm = Math.max(idleRpm, Math.min(maxRpm, shiftDownRpm));
        shiftDownRpmStep = Math.max(0f, shiftDownRpmStep);
        steerDroop = Math.max(0f, Math.min(1f, steerDroop));
        steerSpeedFloor = Math.max(0.05f, Math.min(1f, steerSpeedFloor));
    }

}
