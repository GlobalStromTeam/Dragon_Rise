package com.redabysslucia.dragonrise_reforge.client.toolgun;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.blaze3d.vertex.*;
import com.redabysslucia.dragonrise_reforge.network.ModNetwork;
import com.redabysslucia.dragonrise_reforge.toolgun.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import static com.redabysslucia.dragonrise_reforge.toolgun.ToolPackets.*;

@Mod.EventBusSubscriber(modid="dragonrise_reforge",value=Dist.CLIENT)
public final class ToolClient {
    static int category;
    record Blueprint(net.minecraft.resources.ResourceLocation type,String name,Map<String,String> edits) {}
    static Blueprint armed;
    private static long sequence;
    private static net.minecraft.client.multiplayer.ClientLevel world;
    static String readout="READY";
    private static boolean using, attacking;
    private record Pulse(int player,Vec3 end,long until) {}
    private static final List<Pulse> beams=new ArrayList<>();

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        var mc=Minecraft.getInstance();
        if (!holding(mc.player) || !(e.isAttack() || e.isUseItem())) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        if (mc.screen!=null || mc.player.isSpectator() || e.getHand()!=net.minecraft.world.InteractionHand.MAIN_HAND) return;
        if (e.isAttack()) { if (attacking) return; attacking=true; }
        else { if (using) return; using=true; }
        boolean shift=mc.player.isShiftKeyDown();
        var hit=aim(mc.player);
        if (!shift && e.isUseItem() && hit==null) { mc.setScreen(new ToolScreen(null,null)); return; }
        if (hit!=null) {
            Action action=shift?(e.isAttack()?Action.COPY:Action.PASTE):(e.isAttack()?Action.OPEN:Action.TOOLS);
            request(action,hit.entity(),0,Map.of());
        } else if (!shift && e.isAttack() && armed!=null) {
            var ground=SpawnTool.ground(mc.player);
            if(ground!=null) ModNetwork.PACKET_HANDLER.sendToServer(new SpawnTool.Place(armed.type(),ground.getBlockPos(),++sequence,armed.edits()));
            else mc.player.displayClientMessage(Component.literal("请瞄准 24 格内的空地上表面"),true);
        } else mc.player.displayClientMessage(Component.literal("左键瞄准载具编辑 · 右键打开快捷工具"),true);
    }
    static void request(Action action,VehicleEntity v,long revision,Map<String,Double> values) {
        ModNetwork.PACKET_HANDLER.sendToServer(new Request(action,v==null?-1:v.getId(),
                v==null?new UUID(0,0):v.getUUID(),revision,values));
    }
    @SubscribeEvent public static void key(InputEvent.Key e) {
        var mc=Minecraft.getInstance();
        if (e.getAction()==GLFW.GLFW_PRESS && e.getKey()==GLFW.GLFW_KEY_R && mc.screen==null && holding(mc.player))
            request((e.getModifiers() & GLFW.GLFW_MOD_SHIFT)!=0?Action.REDO:Action.UNDO,null,0,Map.of());
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase!=TickEvent.Phase.END) return;
        var mc=Minecraft.getInstance();
        if (!mc.options.keyUse.isDown()) using=false;
        if (!mc.options.keyAttack.isDown()) attacking=false;
        if(world!=mc.level){world=mc.level;armed=null;SpawnPanel.clearCatalog();}
        if (mc.level==null) { beams.clear(); readout="READY"; return; }
        beams.removeIf(p->mc.level.getGameTime()>=p.until);
        if (holding(mc.player) && mc.screen==null && mc.player.tickCount%4==0) {
            var hit=aim(mc.player);
            readout=hit==null?(armed==null?"READY":mc.font.plainSubstrByWidth(armed.name(),48)):Math.round(hit.entity().getHealth())+" HP";
        }
    }
    public static void template(SpawnTool.Template template){
        if(Minecraft.getInstance().screen instanceof ToolScreen editor) editor.template(template);
    }
    public static void receive(State packet) {
        var mc=Minecraft.getInstance();
        if (mc.level==null || !(mc.level.getEntity(packet.id()) instanceof VehicleEntity v) || !v.getUUID().equals(packet.uuid())) return;
        Tuning.install(v,packet.values());
        if (mc.screen instanceof ToolScreen editor && editor.target==v) {
            editor.receive(packet);
        } else if (packet.open() && holding(mc.player) && mc.screen==null) mc.setScreen(new ToolScreen(v,packet));
        else if (!packet.status().isBlank() && mc.player!=null) mc.player.displayClientMessage(Component.literal("工具枪 · "+packet.status()),true);
    }
    public static void beam(Beam packet) {
        var level=Minecraft.getInstance().level;
        if (level!=null) beams.add(new Pulse(packet.player(),packet.end(),level.getGameTime()+7));
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (beams.isEmpty() || event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc=Minecraft.getInstance();
        if (mc.level==null) return;
        var out=mc.renderBuffers().bufferSource();
        var line=out.getBuffer(RenderType.lines());
        var pose=event.getPoseStack().last();
        Vec3 eye=event.getCamera().getPosition();
        for (var beam:beams) {
            var shooter=mc.level.getEntity(beam.player);
            if (shooter==null) continue;
            Vec3 start=shooter.getEyePosition(event.getPartialTick()).subtract(eye).add(shooter.getLookAngle().scale(.65))
                    .add(shooter.getLookAngle().cross(new Vec3(0,1,0)).scale(.20)).add(0,-.18,0);
            Vec3 end=beam.end.subtract(eye);
            for (int i=-2;i<=2;i++) stroke(line,pose,start.add(0,i*.006,0),end,i==0);
            var rng=new Random(beam.player+mc.level.getGameTime());
            for (int i=0;i<8;i++) {
                Vec3 dir=new Vec3(rng.nextDouble()-.5,rng.nextDouble()-.5,rng.nextDouble()-.5).normalize();
                Vec3 a=end;
                for (int j=1;j<=4;j++) {
                    Vec3 b=end.add(dir.scale(.105*j)).add(0,.13*(rng.nextDouble()-.5),.12*(rng.nextDouble()-.5));
                    stroke(line,pose,a,b,j==1);
                    a=b;
                }
            }
        }
        out.endBatch(RenderType.lines());
    }
    private static void stroke(VertexConsumer out,PoseStack.Pose pose,Vec3 from,Vec3 to,boolean bright) {
        Vec3 n=to.subtract(from).normalize();
        for (Vec3 point:new Vec3[]{from,to}) out.vertex(pose.pose(),(float)point.x,(float)point.y,(float)point.z)
                .color(bright?190:24,bright?245:147,255,255).normal(pose.normal(),(float)n.x,(float)n.y,(float)n.z).endVertex();
    }
    @SubscribeEvent public static void hud(net.minecraftforge.client.event.RenderGuiEvent.Post event) {
        var mc=Minecraft.getInstance();
        if (mc.screen!=null || mc.options.hideGui || !holding(mc.player) || mc.player.isSpectator()) return;
        var g=event.getGuiGraphics();
        int right=g.guiWidth()-7, y=g.guiHeight()-36;
        var label=armed==null?"左键编辑  ·  右键工具":"左键空地生成  "+mc.font.plainSubstrByWidth(armed.name(),90);
        int x=right-mc.font.width(label)-10;
        g.fill(x,y,right,y+16,0xcf263746);
        g.fill(x,y,x+2,y+16,0xffffd453);
        g.drawString(mc.font,label,x+5,y+4,0xffffe387,false);
    }
    public static String mode() {
        return armed==null || readout.endsWith(" HP")?"性能编辑":"实体生成";
    }
    public static String data() { return readout; }
}
