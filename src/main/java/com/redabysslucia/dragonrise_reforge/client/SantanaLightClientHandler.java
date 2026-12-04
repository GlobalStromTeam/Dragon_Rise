package com.redabysslucia.dragonrise_reforge.client;

import com.atsuishio.superbwarfare.client.animation.AnimationPlayType;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.sound.SantanaLoopSoundInstance;
import com.redabysslucia.dragonrise_reforge.entities.SantanaEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * 桑塔纳 V 键「点灯」的客户端驱动：循环动画 + 循环音。
 *
 * <p>为什么不在 {@link SantanaEntity} 里做：实体会在专用服务端的 {@code ModEntities} 静态初始化里
 * 被加载，字段/方法里只要挂着 {@code net.minecraft.client.*} 类型（这里原本是
 * {@code SantanaLoopSoundInstance extends AbstractTickableSoundInstance}），Forge 的
 * RuntimeDistCleaner 就会抛
 * {@code RuntimeException: Attempted to load class net/minecraft/client/resources/sounds/SoundInstance
 * for invalid dist DEDICATED_SERVER}，整个 mod 在服务端 CONSTRUCT 阶段直接失败。
 *
 * <p>所以职责拆成两半：
 * <ul>
 *   <li>服务端 / 双端：{@link SantanaEntity#dr$isLightOn()} 同步位 + {@code SantanaLightMessage} {@code dr$toggleLight()}；</li>
 *   <li>客户端：本类每 tick 扫描已加载的桑塔纳，按同步位起停 {@link SantanaLoopSoundInstance} 与循环动画。</li>
 * </ul>
 * 多人服务器上每个客户端各自实例化自己的 SoundInstance，所以旁观者同样能听到，服务端不播任何声音。
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class SantanaLightClientHandler {

    private SantanaLightClientHandler() {
    }

    /** 实体 id → 正在播的循环音 */
    private static final Map<Integer, SantanaLoopSoundInstance> LOOPS = new HashMap<>();

    /** 已经播上循环动画的实体 id */
    private static final Set<Integer> ANIM_ON = new HashSet<>();

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            stopAll(mc);
            return;
        }

        Set<Integer> alive = new HashSet<>();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof SantanaEntity santana)) {
                continue;
            }
            int id = santana.getId();
            alive.add(id);
            boolean on = santana.dr$isLightOn();

            // ---- 循环动画 ----
            boolean playing = ANIM_ON.contains(id);
            if (on != playing) {
                var animationInstance = santana.getAnimationInstance();
                if (animationInstance != null) {
                    var ctx = animationInstance.getContext();
                    if (on) {
                        ctx.playAnimation(SantanaEntity.LIGHT_ANIMATION, AnimationPlayType.LOOP, 0);
                        ANIM_ON.add(id);
                    } else {
                        ctx.stopAnimation(SantanaEntity.LIGHT_ANIMATION, 0);
                        ANIM_ON.remove(id);
                    }
                }
            }

            // ---- 循环音 ----
            SantanaLoopSoundInstance loop = LOOPS.get(id);
            if (on) {
                if (loop == null) {
                    loop = new SantanaLoopSoundInstance(santana);
                    mc.getSoundManager().play(loop);
                    LOOPS.put(id, loop);
                }
            } else if (loop != null) {
                mc.getSoundManager().stop(loop);
                LOOPS.remove(id);
            }
        }

        // 实体卸载 / 走远 / 换维度：停掉残留实例，避免声音跟着空气跑
        Iterator<Map.Entry<Integer, SantanaLoopSoundInstance>> it = LOOPS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, SantanaLoopSoundInstance> entry = it.next();
            if (!alive.contains(entry.getKey())) {
                mc.getSoundManager().stop(entry.getValue());
                it.remove();
            }
        }
        ANIM_ON.retainAll(alive);
    }

    private static void stopAll(Minecraft mc) {
        for (SantanaLoopSoundInstance loop : LOOPS.values()) {
            mc.getSoundManager().stop(loop);
        }
        LOOPS.clear();
        ANIM_ON.clear();
    }
}
