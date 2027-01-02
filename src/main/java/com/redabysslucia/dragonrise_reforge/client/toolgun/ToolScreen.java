package com.redabysslucia.dragonrise_reforge.client.toolgun;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.math.Axis;
import com.redabysslucia.dragonrise_reforge.toolgun.*;
import com.redabysslucia.dragonrise_reforge.toolgun.Parameters.Field;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import static com.redabysslucia.dragonrise_reforge.toolgun.Parameters.*;
import static com.redabysslucia.dragonrise_reforge.toolgun.ToolPackets.*;

public final class ToolScreen extends Screen {
    static final int INK=0xff243548, MUTED=0xff536574, EDGE=0xff69737c, GOLD=0xffffd453,
            SKY=0xffa9d9ff, WHITE=0xfffafbfc, BLUE=0xff176aa5, GREEN=0xff08783c, RED=0xffbc302c;
    final VehicleEntity target;
    private final Parameters params;
    private final Map<String,Double> base=new HashMap<>(), draft=new HashMap<>();
    private final List<HitArea> hits=new ArrayList<>();
    private record HitArea(int x,int y,int w,int h,Runnable action,String key) {
        boolean inside(double mx,double my) { return mx>=x && mx<x+w && my>=y && my<y+h; }
    }
    private long revision;
    private String status="", hoverLabel="", focus="", ammo="", zone="front", kind="projectile", direction="F";
    int w,h,left,right,bottom,mx,my,tab,scroll,maxScroll,seat,shot=100;
    private float scale,yaw=38,pitch=18,zoom=1;
    private EditBox search,number;
    private boolean rotating,confirm, scrubbing;
    private final ShotPreview previewShot=new ShotPreview();
    private final ArmorPreview armor=new ArmorPreview();
    private final SeatPreview cockpit=new SeatPreview();
    private boolean aiming;
    private double pressX,pressY;
    private final DrivePreview drive=new DrivePreview();
    private final DrivePreview sprint=new DrivePreview(DriveCourse.SPRINT);
    private boolean sprintVisible=true;
    private boolean canSprint() { return (tab==0 || tab==1) && draft.containsKey("F"); }
    private boolean sprintMode() { return canSprint() && sprintVisible; }
    private boolean roadMode() { return tab==2 && draft.containsKey("e.Acceleration"); }
    private int weaponPage;
    private int timelineX,timelineWidth;
    GuiGraphics g;
    private final com.redabysslucia.dragonrise_reforge.client.audio.ToolAudio playerAudio=new com.redabysslucia.dragonrise_reforge.client.audio.ToolAudio();
    private net.minecraft.nbt.CompoundTag info=new net.minecraft.nbt.CompoundTag();
    private int layer,lamp,lightMode,restoreTab,detailScroll;
    private boolean quick;
    private Action service;
    private SpawnPanel spawn;
    void hit(int x,int y,int width,int height,Runnable action) {
        hits.add(new HitArea(x,y,width,height,action,""));
    }
    private Action pending;
    private boolean dark,lampDrag;
    private org.joml.Matrix4f lampProjection;
    private float lampTick;

    public ToolScreen(VehicleEntity target,State packet) {
        super(Component.literal("载具性能编辑器"));
        this.target=target;
        quick=target==null || packet.info().getBoolean("Tools");
        service=target==null || ToolClient.armed!=null ? null : Action.REPAIR;
        tab=ToolClient.category;
        params=target==null?null:new Parameters(target);
        if (params!=null) {
            if (!params.fields.containsKey("audio.idle.source")) layer=6;
            ammo=params.ammoLabels.keySet().stream().findFirst().orElse("");
            if (!supported(tab)) tab=3;
            receive(packet);
        }
    }

    void template(SpawnTool.Template template){
        if(spawn!=null)spawn.template(template);
    }
    void receive(State state) {
        if(state.info()!=null && !state.info().isEmpty()) {
            info=state.info();
            detailScroll=0;
        }
        if (!state.open()) {
            if (!state.status().isBlank()) status=state.status();
            else if (state.revision()!=revision) status="配置已更改，请重新选车";
            return;
        }
        revision=state.revision();
        pending=null;playerAudio.stop();
        base.clear();
        base.putAll(params.defaults);
        base.putAll(state.values());
        base.put("hp",(double)state.health());
        base.putAll(state.reserves());
        derive(base);
        draft.clear(); draft.putAll(base);
        number=null; confirm=false;
        status=state.status();
    }
    @Override public void removed() { playerAudio.stop(); previewShot.close(); drive.close(); sprint.close(); super.removed(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override protected void init() {
        scale=Math.min(width/600f,height/330f);
        if (scale>=1 && scale<1.5) scale=1;
        w=(int)(width/scale); h=(int)(height/scale);
        left=Math.max(100,w/6); right=w-Math.max(214,w/3); bottom=h-34;
        search=new EditBox(font,16,35,left-36,12,Component.literal("搜索"));
        search.setBordered(false);
        search.setTextColor(INK);
        search.setMaxLength(32);
        search.setResponder(t->scroll=0);
        if(spawn!=null)spawn.resize();
        number=null;
    }
    @Override public void tick() {
        if(spawn!=null && quick && service==null)spawn.tick();
        search.tick();
        if (number!=null) number.tick();
        if (!holding(minecraft.player) || target!=null && (!target.isAlive() || target.isRemoved()
                || target.distanceToSqr(minecraft.player)>1024)) onClose();
    }
    private boolean supported(int i) { return params==null || i>=8 || params.fields.values().stream().anyMatch(f->f.category()==i); }
    private double val(String k) { return draft.getOrDefault(k,0d); }
    private static String fmt(double n) {
        return java.math.BigDecimal.valueOf(Math.round(n*1000)/1000d).stripTrailingZeros().toPlainString();
    }
    void text(String s,int x,int y,int color,int space) {
        if (space>0) g.drawString(font,font.plainSubstrByWidth(s,space),x,y,color,false);
    }
    void center(String s,int x,int y,int width,int color) {
        s=font.plainSubstrByWidth(s,width-4);
        text(s,x+(width-font.width(s))/2,y,color,width);
    }
    void box(int x,int y,int width,int height,int color) {
        g.fill(x,y,x+width,y+height,EDGE); g.fill(x+1,y+1,x+width-1,y+height-1,color);
    }
    private void bevel(int x,int y,int width,int height,boolean selected) {
        boolean hover=mx>=x && mx<x+width && my>=y && my<y+height;
        box(x,y,width,height,0xffffffff);
        g.fillGradient(x+2,y+2,x+width-1,y+height-1,selected?0xffffe98e:hover?0xffe1f4ff:WHITE,
                selected?0xffffc523:hover?SKY:0xffd1d4d8);
    }
    void button(String label,int x,int y,int width,boolean selected,Runnable action) {
        bevel(x,y,width,17,selected);
        center(label,x,y+5,width,INK);
        hits.add(new HitArea(x,y,width,17,action,""));
    }
    void band(String title,int x,int y,int width) {
        g.fillGradient(x,y,x+width,y+15,0xffaddbff,0xff7bbbf2);
        text(title,x+5,y+4,0xff123f61,width-8);
    }
    private void select(int n) {
        playerAudio.stop(); pending=null;lampDrag=false;detailScroll=0;
        previewShot.reset();
        if (n!=tab) status=switch(n) {
            case 3 -> "点击车体攻击 · 伤害为估算，不触发脚本";
            case 5 -> "点击编号进入视角 · Esc 返回";
            case 6 -> "试听只在本机播放";
            case 7 -> "拖动光点定位 · 滚轮缩放";
            case 8 -> "按本存档车型保留最近 20 步";
            default -> "";
        };
        if (canSprint() && n!=0 && n!=1) sprint.close();
        if (n!=tab && (n==0 || n==1)) {
            if (!canSprint()) sprint.restart();
            sprintVisible=true;
        }
        if (tab==2 && n!=2) drive.close();
        if (tab!=2 && n==2) drive.restart();
        ToolClient.category=tab=n;
        scroll=0; confirm=false; focus=""; search.setValue("");
    }

    @Override public void render(GuiGraphics graphics,int mouseX,int mouseY,float tick) {
        g=graphics; mx=(int)(mouseX/scale); my=(int)(mouseY/scale);
        hits.clear(); hoverLabel="";
        g.pose().pushPose(); g.pose().scale(scale,scale,1);
        if (insideSeat()) {
            renderSeat();
            g.pose().popPose();
            return;
        }
        g.fill(0,0,w,h,0x440e141e);
        g.fill(5,22,w-5,h-5,0xc7a3a8ae);
        g.renderOutline(5,22,w-10,h-27,EDGE);
        button("性能编辑",9,5,96,!quick,()->switchPage(false));
        button("快捷工具",108,5,96,quick,()->switchPage(true));
        text(target==null?"未选择载具":target.getName().getString()+"   #"+target.getId(),215,10,WHITE,w-255);
        button("×",w-27,6,21,false,this::onClose);
        if (quick) {
            toolsPage(tick);
            g.pose().popPose();
            return;
        }
        if(target==null){
            box(9,27,w-18,h-36,WHITE);
            band("性能编辑   /   未选择载具",11,29,w-22);
            center("关闭此页后，左键瞄准 24 格内的载具进入性能编辑。",0,h/2-16,w,INK);
            button("返回游戏选车",w/2-54,h/2+8,108,true,this::onClose);
            g.pose().popPose();return;
        }
        box(9,27,left-8,20,0xffffffff);
        if (search.getValue().isEmpty() && !search.isFocused()) text("搜索参数…",15,34,MUTED,left-30);
        search.render(g,mx,my,tick);
        text("⌕",left-13,33,BLUE,12);
        box(9,49,left-8,bottom-47,WHITE);
        band("载具性能",11,51,left-12);
        g.fill(19,70,20,213,0xffc4ccd4);
        for (int n=0;n<CATEGORIES.length;n++) {
            int y=69+n*17, index=n;
            if (!supported(n)) continue;
            g.fill(19,y+7,28,y+8,0xffc4ccd4);
            box(27,y+4,10,9,n==tab?GOLD:SKY);
            if (n==tab) g.fill(39,y, left-2,y+15,GOLD);
            else if (mx>=12 && mx<left && my>=y && my<y+16) g.fill(39,y,left-2,y+15,SKY);
            text(CATEGORIES[n],42,y+4,INK,left-45);
            hits.add(new HitArea(12,y,left-12,16,()->select(index),""));
        }
        band("操作",11,227,left-12);
        int line=249;
        for (String help:List.of("左键  编辑载具","右键  快捷工具","Shift 左键  复制","Shift 右键  粘贴","R  撤销","Shift R  重做","滚轮  调整数值")) {
            if(line+10<bottom-27) text(help,16,line,MUTED,left-20); line+=14;
        }
        g.fill(left+4,27,right-3,bottom+2,0xbad2d7db);
        box(right,27,w-right-9,bottom-25,WHITE);
        if (info.contains("Single")) button("清除单车覆盖",13,bottom-24,left-17,false,()->ask(Action.CLEAR));
        if(tab==8) { utility(); footer(); }
        else {
            panel(tick);
            preview(tick);
            footer();
        }
        if (!hoverLabel.isEmpty()) {
            int width=Math.min(w-24,font.width(hoverLabel)+10);
            int x=Math.min(w-12-width,mx+6);
            box(x,my-19,width,16,0xfffff8d8);
            text(hoverLabel,x+5,my-15,INK,width-9);
        }
        if (confirm) {
            g.pose().translate(0,0,600);
            g.fill(0,0,w,h,0x68000000);
            hits.clear();
            if(pending!=null) { confirmAction();g.pose().popPose();return; }
            int x=w/2-136,y=h/2-42;
            box(x,y,272,84,WHITE); band("确认应用整型",x+2,y+2,268);
            center("更新本存档同车型及新车，如何处理单车例外？",x,y+26,272,INK);
            center("当前血量和虚拟备弹不随车型复制。",x,y+42,272,MUTED);
            button("取消",x+6,y+60,55,false,()->confirm=false);
            button("保留单车例外",x+64,y+60,99,true,()->{confirm=false;apply(true,true);});
            button("覆盖全部",x+166,y+60,100,false,()->{confirm=false;apply(true,false);});
        }
        g.pose().popPose();
    }

    public boolean insideSeat() { return !quick && tab==5 && target!=null && cockpit.active; }
    public boolean hideForSeat(net.minecraft.world.entity.Entity v) { return insideSeat() && cockpit.hideHull && target==v; }
    public SeatPreview.View seatView(float tick) { return cockpit.view(target,seat,tick,draft); }
    private void enterSeat(int index,int mode) {
        seat=index; scroll=0; rotating=aiming=scrubbing=false;
        cockpit.enter(mode);
        search.setFocused(false);
    }
    private void exitSeat() {
        cockpit.active=false;
        cockpit.hideHull=false;
        rotating=false;
        hits.clear();
    }
    private void renderSeat() {
        int x=w/2-215;
        box(x,8,430,29,0xe9f2f6fc);
        button("<",x+5,14,24,false,()->{seat(-1);cockpit.enter(0);});
        button(">",x+167,14,24,false,()->{seat(1);cockpit.enter(0);});
        center("座位 "+(seat+1)+" / "+target.computed().seats().size()+"   "+cockpit.source,x+30,19,136,INK);
        button("乘坐",x+198,14,48,cockpit.mode==0,()->cockpit.enter(0));
        var cam=target.getSeat(seat).getCameraPos();
        if (cam!=null && !cam.getZoomPosition().isBlank())
            button("瞄准",x+248,14,48,cockpit.mode==1,()->cockpit.enter(1));
        button("第三人称",x+298,14,60,cockpit.mode==2,()->cockpit.enter(2));
        button("返回模型",x+360,14,65,false,this::exitSeat);
        g.fill(w/2-5,h/2,w/2+6,h/2+1,0xbfffffff);
        g.fill(w/2,h/2-5,w/2+1,h/2+6,0xbfffffff);
        int y=h-38;
        box(x,y,430,29,0xe9f2f6fc);
        text("拖动环顾   ← → 换座   Esc 返回   仅预览，不占座",x+9,y+10,INK,288);
        button("回正",x+304,y+6,45,false,cockpit::reset);
        button(cockpit.hideHull?"显示车体":"隐藏车体",x+352,y+6,72,cockpit.hideHull,()->cockpit.hideHull=!cockpit.hideHull);
    }

    private void cycleField(Field f,int step) {
        playerAudio.stop();
        change(f.key(),Math.floorMod((int)val(f.key())+step,(int)f.max()+1));
    }
    private void nextLayer(int delta) {
        playerAudio.stop();
        for(int i=0;i<Equipment.LAYERS.length;i++){
            layer=Math.floorMod(layer+delta,Equipment.LAYERS.length);
            if (draft.containsKey(Equipment.audio(Equipment.LAYERS[layer])+"source")) break;
        }
        scroll=0;
    }
    private int kitControls(int x,int y,int width) {
        if (tab==6) {
            button("<",x,y,19,false,()->nextLayer(-1));
            button(Equipment.TITLES[layer]+" · 音效层",x+21,y,width-42,true,()->nextLayer(1));
            button(">",x+width-19,y,19,false,()->nextLayer(1));
        } else {
            for(int i=0;i<Equipment.LIGHTS;i++) {
                int slot=i;
                int start=x+i*width/Equipment.LIGHTS;
                button(""+(i+1),start,y,width/Equipment.LIGHTS-1,i==lamp,()->{lamp=slot;scroll=0;});
            }
        }
        return y+20;
    }
    private void kitPreview(int x,int end,int size,org.joml.Matrix4f projection,float tick,float factor) {
        g.fill(x,end,x+size,end+52,WHITE);
        if(tab==6) {
            String k=Equipment.LAYERS[layer], key=Equipment.audio(k);
            int source=(int)val(key+"source"),cell=(size-8)/3;
            button("车外试听",x+3,end+4,cell-1,false,()->status=playerAudio.preview(target,k,draft,false));
            button("车内试听",x+4+cell,end+4,cell-1,false,()->status=playerAudio.preview(target,k,draft,true));
            button("停止",x+5+2*cell,end+4,cell,false,()->{playerAudio.stop();status="试听已停止";});
            text(Equipment.TITLES[layer]+"   "+(source==0?Equipment.name(key,0):Equipment.SOUNDS.get(source)),x+6,end+27,INK,size-10);
            text("试听当前层，修改后重新试听。切换页面自动停止",x+6,end+40,MUTED,size-10);
            return;
        }
        lampProjection=projection;lampTick=tick;
        clip(x,44,x+size,end);
        var pose=g.pose();pose.pushPose();pose.translate(0,0,540);
        for(int i=0;i<Equipment.LIGHTS;i++) {
            var l=ToolLights.Lamp.read(target,draft,i);
            if (!l.enabled() && i!=lamp)continue;
            var delta=l.position(target,tick).subtract(target.position());
            var point=projection.transformPosition(new Vector3f((float)delta.x,(float)delta.y,(float)delta.z));
            int px=Math.round(point.x/scale),py=Math.round(point.y/scale);
            if (px<x || px>=x+size || py<44 || py>=end)continue;
            boolean on=l.active(dark,lightMode!=3,lightMode==1,lightMode==2,target.level().getGameTime());
            int r=Mth.clamp(Math.round(factor*l.size()),2,18);
            if(on)for(int n=4;n>=1;n--){
                int alpha=Mth.clamp((int)(l.gain()*(n==1?218:58f/n)),0,255);
                g.fill(px-r*n,py-r*n,px+r*n,py+r*n,alpha<<24|l.rgb());
            }
            g.renderOutline(px-7,py-7,15,15,i==lamp?GOLD:WHITE);
            text(""+(i+1),px+9,py-6,dark?WHITE:INK,14);
            int index=i;
            hits.add(new HitArea(px-8,py-8,17,17,()->{lamp=index;lampDrag=true;scroll=0;},""));
        }
        pose.popPose();g.disableScissor();
        int cell=(size-8)/4;
        String key=Equipment.lamp(lamp);
        button(dark?"夜间":"白天",x+3,end+4,cell-1,dark,()->dark=!dark);
        button(List.of("行驶","刹车","倒车","停车").get(lightMode),x+4+cell,end+4,cell,false,()->lightMode=(lightMode+1)%4);
        button("镜像复制",x+5+cell*2,end+4,cell,false,()->{
            int other=lamp^1;
            for(String k:params.fields.keySet()) if(k.startsWith(key)) {
                String suffix=k.substring(key.length());
                draft.put(Equipment.lamp(other)+suffix,suffix.equals("x")?-val(k):val(k));
            }
            status="已镜像到灯位 "+(other+1);
        });
        button(val(key+"enabled")==1?"关闭灯位":"启用灯位",x+6+cell*3,end+4,cell,val(key+"enabled")==1,
                ()->change(key+"enabled",1-val(key+"enabled")));
        text("拖动方框定位，旋转后再调深度。镜像覆盖配对灯位",x+5,end+27,INK,size-10);
        text("灯位 "+(lamp+1)+"  X "+one(val(key+"x"))+"   Y "+one(val(key+"y"))+"   Z "+one(val(key+"z")),x+5,end+40,MUTED,size-10);
    }
    private void moveLamp(double dx,double dy) {
        if(lampProjection==null)return;
        var delta=new org.joml.Matrix4f(lampProjection).invert().transformDirection(new Vector3f((float)dx,(float)dy,0));
        var local=target.getVehicleTransform(lampTick).invert().transformDirection(new Vector3d(delta.x,delta.y,delta.z));
        if(!local.isFinite())return;
        for(int i=0;i<3;i++) {
            String k=Equipment.lamp(lamp)+"xyz".charAt(i);
            var f=params.fields.get(k);
            draft.put(k,Math.round(Mth.clamp(val(k)+local.get(i),f.min(),f.max())*1000)/1000d);
        }
    }

    private static final List<Action> SERVICES=List.of(Action.REPAIR,Action.UPRIGHT,Action.CREW,Action.CLEAR_CREW);
    private void switchPage(boolean tools) {
        quick=tools;
        rotating=lampDrag=scrubbing=aiming=false;
        search.setFocused(false);
        playerAudio.stop();
        if(tools) { previewShot.reset(); drive.close(); sprint.close(); }
        else {
            if(canSprint() && sprintVisible)sprint.restart();
            if(target!=null && tab==2)drive.restart();
        }
    }

    private void toolsPage(float tick) {
        int side=Math.max(150,w/4), edge=w-Math.max(225,w/3);
        box(9,27,side-8,bottom-25,WHITE);
        band("工具列表",11,29,side-12);
        for(int i=0;i<=SERVICES.size();i++){
            Action a=i==0?null:SERVICES.get(i-1);
            button(a==null?"实体生成":caption(a),15,48+i*19,side-20,service==a,()->{
                service=a; status=""; rotating=false;
            });
        }
        if(spawn==null)spawn=new SpawnPanel(this);
        if(service==null) {spawn.draw(tick,side,edge);return;}
        band("操作",11,151,side-12);
        text("右键对车打开本页",16,177,INK,side-22);
        text("左键对车进入性能编辑",16,195,INK,side-22);
        text("维护操作不可撤销",16,219,RED,side-22);
        g.fill(side+4,27,edge-4,bottom+2,0xbad2d7db);
        band("三维预览",side+5,29,edge-side-10);
        box(edge,27,w-edge-9,bottom-25,WHITE);
        int x=edge+5,rw=w-edge-19;
        band(caption(service),x,30,rw);
        if(target==null){
            center("右键瞄准载具以使用本工具",side, h/2,edge-side,INK);
            text("未选择载具",x+5,60,RED,rw-10);
            button("返回游戏选车",x,90,rw,true,this::onClose);
        } else {
            spawn.model(target,tick,side+5,45,edge-5,bottom-24);
            center("拖动旋转   滚轮缩放",side,bottom-15,edge-side,MUTED);
            text(target.getName().getString(),x+4,57,INK,rw-8);
            text("生命  "+one(target.getHealth())+" / "+one(target.getMaxHealth()),x+4,78,INK,rw-8);
            text("乘员  "+target.getPassengers().size()+" / "+target.getMaxPassengers(),x+4,96,INK,rw-8);
            text("乘员方案  "+VehicleService.crewType(target),x+4,114,INK,rw-8);
            band("仅当前车 · 操作不可撤销",x,141,rw);
            var lines=font.split(Component.literal(explanation(service)),rw-12);
            int y=168;
            for(var line:lines){g.drawString(font,line,x+5,y,INK,false);y+=13;}
            button("执行  "+caption(service),x,210,rw,true,()->action(service));
            text(status,x+4,244,BLUE,rw-8);
        }
        text(status,13,h-22,INK,w-150);
        button("返回游戏",w-108,h-27,94,false,this::onClose);
    }

    static String caption(Action a) {
        return switch(a) {
            case CREW -> "填充 NPC 乘员";
            case CLEAR_CREW -> "清空 NPC 乘员";
            case REPAIR -> "维修整车";
            case UPRIGHT -> "自动翻正";
            case CLEAR -> "清除单车覆盖";
            case RESTORE -> "恢复此分类";
            case TYPE -> "整型覆盖";
            case KEEP -> "整型保留例外";
            case PASTE -> "粘贴";
            case UNDO -> "撤销";
            case REDO -> "重做";
            default -> "本车修改";
        };
    }
    private String explanation(Action a) {
        return switch(a) {
            case CREW -> "仅限静止空车，按车型原生方案填充战斗岗位。";
            case CLEAR_CREW -> "移除直接搭乘的战斗 NPC，保留玩家及其他乘客。";
            case REPAIR -> "恢复车体、两侧轮组、引擎及所有炮塔，清除燃烧。";
            case UPRIGHT -> "仅限静止空车。检查牵引、地面及车体净空。";
            case CLEAR -> "撤掉当前 UUID 的例外，立即继承本存档车型配置。";
            case RESTORE -> "本车的「"+CATEGORIES[restoreTab]+"」将回到所选修改之前。";
            default -> "";
        };
    }

    private void action(Action a) {
        if (draft.keySet().stream().anyMatch(this::changed)) {status="先应用或撤销草稿";return;}
        var values=a==Action.RESTORE?Map.of("index",(double)info.getInt("Index"),"category",(double)restoreTab):Map.<String,Double>of();
        ToolClient.request(a,target,revision,values);
        status="等待服务端 · "+caption(a);
    }
    private void ask(Action a) {
        if (draft.keySet().stream().anyMatch(this::changed)) {status="先应用或撤销草稿";return;}
        pending=a;confirm=true;
    }
    private void confirmAction() {
        int x=w/2-153,y=h/2-43;
        box(x,y,306,86,WHITE);band(caption(pending),x+2,y+2,302);
        center(explanation(pending),x,y+24,306,INK);
        center("写入本车，支持撤销",x,y+41,306,RED);
        button("取消",x+10,y+60,135,false,()->{confirm=false;pending=null;});
        button("确认执行",x+159,y+60,137,true,()->{confirm=false;action(pending);pending=null;});
    }
    private void utility() {
        int x=left+6,size=right-x-5,rx=right+4,rw=w-right-17;
        band(CATEGORIES[tab]+"   /   "+target.getName().getString()+"  #"+target.getId(),x,29,size);
        box(x,45,size,bottom-43,WHITE);
        band("最近 20 步 · 同一存档车型",rx,29,rw);
        journal(x,size,rx,rw);
    }

    private static String show(double n) { return Double.isFinite(n)?fmt(n):"未知"; }
    private String describe(String k,double n) {
        if(k.startsWith("audio.") && k.endsWith(".source"))return Equipment.name(k,(int)n);
        if(k.startsWith("lamp.") && k.endsWith(".type") && n>=0 && n<Equipment.TYPES.length)return Equipment.TYPES[(int)n];
        return show(n);
    }
    private void journal(int x,int width,int rx,int rw) {
        var list=info.getList("History",10);
        int cursor=info.getInt("Cursor"),selected=info.getInt("Index");
        int rows=(bottom-75)/29;
        maxScroll=Math.max(0,list.size()-rows);scroll=Mth.clamp(scroll,0,maxScroll);
        for(int i=scroll;i<Math.min(scroll+rows,list.size());i++){
            int idx=list.size()-1-i,y=48+29*(i-scroll);
            var record=list.getCompound(idx);
            g.fill(rx,y,rx+rw,y+27,idx==selected?GOLD:i%2==0?0xffedf1f5:WHITE);
            String date=new java.text.SimpleDateFormat("MM-dd HH:mm:ss").format(new Date(record.getLong("Time")));
            text(date+"   "+record.getString("Player"),rx+4,y+3,INK,rw-8);
            text((idx<cursor?"已应用":"已撤销")+"   "+caption(Action.valueOf(record.getString("Action"))),rx+4,y+15,idx<cursor?BLUE:MUTED,rw-8);
            hits.add(new HitArea(rx,y,rw,27,()->ToolClient.request(Action.INSPECT,target,revision,Map.of("index",(double)idx)),""));
        }
        text("滚轮翻页   已应用 "+cursor+" / "+list.size(),rx+5,bottom-16,MUTED,rw-10);
        button("撤销上一步",x+6,51,width/2-8,false,this::undo);
        button("重做下一步",x+width/2+2,51,width/2-8,false,()->action(Action.REDO));
        if(list.isEmpty()){center("暂无修改记录",x,102,width,MUTED);return;}
        var record=list.getCompound(selected);
        boolean global=record.getBoolean("Global");
        boolean here=record.getUUID("Target").equals(target.getUUID());
        text((global?"整型":here?"本车":"其他单车")+"   "+record.getString("Player")+"   "+
                new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(record.getLong("Time"))),x+8,77,INK,width-16);
        text(global?(record.getString("Action").equals("KEEP")?"保留单车例外":"清除例外 "+record.getInt("Exceptions")+" 辆"):record.getUUID("Target").toString(),x+8,92,MUTED,width-16);
        band("参数 / 修改前 → 修改后",x+4,108,width-8);
        var before=ToolStore.read(info.getCompound("From"));var after=ToolStore.read(info.getCompound("To"));
        var keys=new TreeSet<String>();keys.addAll(before.keySet());keys.addAll(after.keySet());
        var changes=keys.stream().filter(k->!Objects.equals(before.get(k),after.get(k))).toList();
        int n=(bottom-177)/15;
        detailScroll=Mth.clamp(detailScroll,0,Math.max(0,changes.size()-n));
        for(int i=detailScroll;i<Math.min(detailScroll+n,changes.size());i++){
            String key=changes.get(i);Field f=params.fields.get(key);
            String old=before.containsKey(key)?describe(key,before.get(key)):f==null?"未知":describe(key,f.initial());
            String next=after.containsKey(key)?describe(key,after.get(key)):f==null?"未知":describe(key,f.initial());
            int y=128+(i-detailScroll)*15;
            text(f==null?key:f.group()+" · "+f.label(),x+8,y,INK,width/2-10);
            text(old+" → "+next,x+width/2,y,BLUE,width/2-6);
            if(f!=null) hits.add(new HitArea(x+5,y-2,width-10,14,()->restoreTab=f.category(),""));
        }
        if(changes.isEmpty())text("覆盖范围变更",x+7,129,MUTED,width-12);
        if(global||here) {
            text("选择要恢复的分类，或点击上方差异",x+8,bottom-43,MUTED,width-16);
            button(CATEGORIES[restoreTab]+"  >",x+6,bottom-25,width/2-8,false,()->restoreTab=(restoreTab+1)%8);
            button("恢复此分类到本车",x+width/2+2,bottom-25,width/2-8,true,()->ask(Action.RESTORE));
        } else center("请先选中对应车辆",x,bottom-23,width,MUTED);
    }

    private boolean visible(Field f) {
        String q=search.getValue().trim().toLowerCase(Locale.ROOT);
        if (f.category()!=tab) return false;
        if (!q.isEmpty() && !(f.label()+f.group()+f.key()).toLowerCase(Locale.ROOT).contains(q)) return false;
        String key=f.key();
        if (tab==1) {
            if (!key.startsWith(direction)) return false;
            if (key.length()>1 && Integer.parseInt(key.substring(1,key.indexOf('.')))>val(direction)) return false;
        }
        if (tab==6 && !key.equals("audio.inside") && !key.startsWith(Equipment.audio(Equipment.LAYERS[layer]))) return false;
        if (tab==7 && !key.startsWith(Equipment.lamp(lamp))) return false;
        if (tab==5 && (!key.startsWith("s"+seat+".") || key.contains(".entry") && val("s"+seat+".boarding")==0)) return false;
        if (tab==4) {
            boolean common=key.equals(Recoil.VEHICLE) || key.startsWith(Recoil.SLIDE);
            if (!common && !key.startsWith(ammo) && !key.equals("reserve."+weapon())) return false;
            if (q.isEmpty()) {
                int page=common?0:switch (key.substring(key.lastIndexOf('.')+1)) {
                    case "recoil","stroke","frequency","damping" -> 0;
                    case "shake","shakePower","shakeTime","shakeRadius","flash","flashSize","sound","soundRadius" -> 1;
                    case "velocity","spread","damage","blast","radius","penetration" -> 2;
                    default -> 3;
                };
                if (page!=weaponPage) return false;
            }
        }
        return true;
    }
    private String weapon() { return ammo.isEmpty()?"":ammo.substring(4,ammo.lastIndexOf('/')); }
    private void cycle(List<String> options,int delta) {
        if (options.isEmpty()) return;
        previewShot.reset();
        ammo=options.get(Math.floorMod(options.indexOf(ammo)+delta,options.size()));
        scroll=0;
    }
    private int tools(int x,int y,int size) {
        if (tab==6 || tab==7) return kitControls(x,y,size);
        if (tab==1) {
            int cell=size/4;
            button("前进",x,y,cell-1,direction.equals("F"),()->{direction="F";scroll=0;});
            button("倒车",x+cell,y,cell-1,direction.equals("R"),()->{direction="R";scroll=0;});
            button("均分",x+cell*2,y,cell-1,false,()->spread(false));
            button("等比",x+cell*3,y,cell-1,false,()->spread(true));
            return y+20;
        }
        if (tab==4 || tab==5) {
            int seats=target.computed().seats().size();
            if (seats>0) {
                button("<",x,y,19,false,()->seat(-1));
                button("座位 "+(seat+1)+" / "+seats+(tab==5?" · 进入视角":""),x+21,y,size-42,false,()->{if(tab==5)enterSeat(seat,0);else seat(1);});
                button(">",x+size-19,y,19,false,()->seat(1)); y+=19;
            }
            if (tab==4) {
                var options=weapons();
                if (options.isEmpty()) { text("该座位没有可控武器",x+5,y+5,MUTED,size-8); return y+19; }
                String current=weapon();
                if (!options.contains(current)) { chooseGun(options.get(0)); current=weapon(); }
                String name=current;
                button("武器   "+name+"  >",x,y,size,false,()->chooseGun(options.get((options.indexOf(name)+1)%options.size())));
                var rounds=params.ammoLabels.keySet().stream().filter(k->k.startsWith("gun."+name+"/")).toList();
                button("<",x,y+19,19,false,()->cycle(rounds,-1));
                button(params.ammoLabels.getOrDefault(ammo,""),x+21,y+19,size-42,true,()->cycle(rounds,1));
                button(">",x+size-19,y+19,19,false,()->cycle(rounds,1)); y+=39;
                var tabs=List.of("后坐","声光震动","弹道","装填热量");
                for (int i=0;i<tabs.size();i++) {
                    int page=i;
                    button(tabs.get(i),x+i*size/4,y,size/4-1,weaponPage==page && search.getValue().isEmpty(),
                            ()->{weaponPage=page;scroll=0;search.setValue("");});
                }
                y+=20;
            }
        }
        return y;
    }
    private void seat(int delta) {
        previewShot.reset();
        int n=target.computed().seats().size();
        seat=Math.floorMod(seat+delta,n); scroll=0;
    }
    private List<String> weapons() {
        if (target.computed().seats().isEmpty()) return new ArrayList<>(params.mountNames.keySet());
        return params.mountNames.keySet().stream().filter(n->val("s"+seat+".control."+n)==1).toList();
    }
    private void chooseGun(String name) {
        previewShot.reset();
        ammo=params.ammoLabels.keySet().stream().filter(k->k.startsWith("gun."+name+"/")).findFirst().orElse("");
        scroll=0;
    }
    private void panel(float tick) {
        int x=right+4,size=w-right-17;
        band(CATEGORIES[tab]+"   /   参数设置",x-2,29,size+4);
        int top=tools(x,47,size);
        int end=bottom-51;
        var rows=params.fields.values().stream().filter(this::visible).toList();
        if (tab==4 && weapons().isEmpty()) rows=List.of();
        int length=0;
        String last="";
        for (var f:rows) {
            if (!last.equals(f.group())) length+=15;
            last=f.group(); length+=19;
        }
        maxScroll=Math.max(0,length-(end-top));
        scroll=Mth.clamp(scroll,0,maxScroll);
        int y=top-scroll;
        last="";
        clip(x,top,x+size,end);
        for (var f:rows) {
            if (!last.equals(f.group())) {
                if (y+15>=top && y<end) band(f.group(),x,y,size-5);
                y+=15;
            }
            last=f.group();
            if (y+18>=top && y<end) row(f,x,y,size-6,tick,y>=top && y+17<=end);
            y+=19;
        }
        g.disableScissor();
        if (maxScroll>0) {
            int bar=Math.max(12,(end-top)*(end-top)/length);
            int by=top+(end-top-bar)*scroll/maxScroll;
            g.fill(x+size-4,top,x+size,end,0xffdfe2e5);
            g.fill(x+size-4,by,x+size,by+bar,0xff8695a2);
        }
        if (tab==4 && weaponPage==0 && search.getValue().isEmpty() && !rows.isEmpty()
                && draft.containsKey(ammo+"stroke") && end-y>=50)
            travelCurve(x,y+2,size,end-y-3);
        band(roadMode()?"本次演算概览":"性能概览",x-2,end+2,size+4);
        String a="生命  "+fmt(val("hp"))+" / "+fmt(val("maxHp")), b="附加固定减伤  "+fmt(val("fixed"))+" HP";
        if (tab==6) {
            String k=Equipment.audio(Equipment.LAYERS[layer]);
            a="音源  "+Equipment.name(k,(int)val(k+"source"));
            b="车内音量  "+fmt(val(k+"gain")*(1-val("audio.inside")/100));
        } else if (tab==7) {
            var light=ToolLights.Lamp.read(target,draft,lamp);
            a="颜色   "+String.format(Locale.ROOT,"#%06X",light.rgb());
            b="实际条件   "+Equipment.TYPES[light.type()]+(light.night()?" · 仅夜间":"");
            box(x+size-37,end+19,29,13,0xff000000|light.rgb());
        } else if (tab==4 && !weapons().isEmpty()) {
            var gun=params.shots.get(ammo);
            double rpm=val(ammo+"rpm")*gun.rate(),heat=val(ammo+"heat");
            a="直击 DPS  "+fmt(val(ammo+"damage")*rpm*gun.count()/60)+"    理论 "+fmt(rpm)+" RPM";
            b=heat>0?"忽略散热    "+(int)Math.ceil(100/heat)+" 发过热":"单发不积热";
        } else if (roadMode() && drive.frame!=null) {
            a="最大速度  "+one(drive.maximumSpeed())+" km/h";
            b=drive.overview();
        } else if (tab!=3 && draft.containsKey("calc.kw")) {
            double kw=val("mass")*val("e.Acceleration")*val(FORWARD)/9;
            a=fmt(kw)+" kW    "+fmt(kw/val("mass"))+" kW/t";
            b="红线等效扭矩  "+fmt(9549.2966*kw/val("red"))+" N·m";
        }
        text(a,x+4,end+21,INK,size-7); text(b,x+4,end+36,MUTED,size-7);
    }

    private void travelCurve(int x,int y,int width,int height) {
        var slide=Recoil.Slide.read(draft,ammo);
        if (slide.stroke()<=0) {
            text("行程设为正值可预览复进曲线",x+5,y+8,MUTED,width-10);
            return;
        }
        band("单发复进   "+Math.round(slide.peakTime()*1000)+" ms 达到最大行程",x,y,width);
        int baseline=y+Math.min(64,height-4),l=x+5,w=width-12;
        int range=baseline-y-20;
        double duration=Math.max(.4,slide.peakTime()*5);
        g.fill(l,baseline,l+w,baseline+1,EDGE);
        for (int i=0;i<w;i+=2) {
            int dy=(int)Math.round(range*slide.travel(duration*i/w)/slide.stroke());
            g.fill(l+i,baseline-dy,l+i+2,baseline,0xffd6ebff);
            g.fill(l+i,baseline-dy-1,l+i+2,baseline-dy+1,BLUE);
        }
        if (previewShot.running() && previewShot.age()<duration) {
            int cursor=l+(int)(w*previewShot.age()/duration);
            g.fill(cursor,y+17,cursor+2,baseline+1,0xffde9404);
        }
        if (height>76) {
            text("0 s",l,baseline+3,MUTED,32);
            text(fmt(duration)+" s",l+w-40,baseline+3,MUTED,40);
        }
    }

    private String cellValue(double n) {
        for (int places=3;places>=0;places--) {
            String s=java.math.BigDecimal.valueOf(n).setScale(places,java.math.RoundingMode.HALF_UP)
                    .stripTrailingZeros().toPlainString();
            if (font.width(s)<=42) return s;
        }
        return fmt(n);
    }

    private void row(Field f,int x,int y,int size,float tick,boolean active) {
        String k=f.key();
        if(k.endsWith(".source") && tab==6 || k.endsWith(".type") && tab==7){
            int id=(int)val(k);
            String name=tab==6?Equipment.name(k,id):Equipment.TYPES[id];
            if(active) {
                button("<",x,y,18,false,()->cycleField(f,-1));
                button(f.label()+"   "+name,x+20,y,size-40,changed(k),()->cycleField(f,1));
                button(">",x+size-18,y,18,false,()->cycleField(f,1));
            } else center(name,x,y+4,size,INK);
            return;
        }
        boolean dirty=changed(k), editing=number!=null && k.equals(focus);
        int field=x+size-80, end=x+size;
        if (dirty) g.fill(x,y,end,y+18,0xffffedaf);
        else if (focus.equals(k) || mx>=x && mx<end && my>=y && my<y+18) g.fill(x,y,end,y+18,0xffd7edff);
        String unit=f.unit().isBlank() || f.unit().equals("开关")?"":" "+f.unit();
        text(f.label()+unit,x+3,y+5,INK,size-85);
        if (active && !confirm && mx>=x && mx<end && my>=y && my<y+18 && font.width(f.label()+unit)>size-85)
            hoverLabel=f.label()+unit;
        bevel(field,y+1,16,16,false); bevel(end-16,y+1,16,16,false);
        center("−",field,y+5,16,INK); center("+",end-16,y+5,16,INK);
        box(field+17,y+1,46,16,editing?0xffe9f8ff:0xffffffff);
        if (editing) {
            number.setX(field+20); number.setY(y+5); number.render(g,mx,my,tick);
        } else center(f.unit().equals("开关")?(val(k)==1?"开":"关"):cellValue(val(k)),field+17,y+5,46,
                dirty?(val(k)>base.get(k)?GREEN:RED):BLUE);
        if (active) hits.add(new HitArea(x,y,size,18,()->{
            focus=k;
            if (mx>=end-16) adjust(k,1);
            else if (mx>=field && mx<field+17) adjust(k,-1);
            else if (f.unit().equals("开关")) change(k,1-val(k));
            else edit(f);
        },k));
    }

    private boolean changed(String key) { return Math.abs(val(key)-base.getOrDefault(key,0d))>1e-7; }
    private Map<String,Double> changes(boolean type) {
        Map<String,Double> result=new TreeMap<>();
        for (Field f:params.fields.values()) {
            String k=f.key();
            if (f.derived()) continue;
            if (f.live()?(!type && changed(k)):Math.abs(val(k)-f.initial())>1e-7) result.put(k,val(k));
        }
        return result;
    }
    private void apply(boolean type) { apply(type,false); }
    private void apply(boolean type,boolean keep) {
        Map<String,Double> changes=changes(type);
        if (changes.size()>256) { status="一次最多 256 个覆盖项"; return; }
        try {
            ToolClient.request(type?(keep?Action.KEEP:Action.TYPE):Action.APPLY,target,revision,params.checked(changes,type));
            status="等待服务器确认…";
        } catch (IllegalArgumentException e) { status=e.getMessage(); }
    }
    private void undo() {
        if (draft.keySet().stream().anyMatch(this::changed)) {
            draft.clear(); draft.putAll(base);
            status="已撤销未应用的改动";
        } else ToolClient.request(Action.UNDO,target,revision,Map.of());
    }
    private void footer() {
        boolean dirty=draft.keySet().stream().anyMatch(this::changed);
        int y=h-27, x=w-284;
        text((dirty?"● 未应用   ":"")+status,13,y+5,dirty?0xff684400:0xff142f42,x-17);
        button("恢复默认",x,y,65,false,()->{
            draft.clear();draft.putAll(params.defaults);derive(draft);
            for (var f:params.fields.values()) if (f.live()) draft.put(f.key(),base.get(f.key()));
            draft.put("hp",Math.min(base.get("hp"),val("maxHp")));
            status="默认值已载入，选择应用范围";
        });
        button("撤销",x+68,y,46,false,this::undo);
        button("应用当前车",x+117,y,78,dirty,()->apply(false));
        button("应用整型",x+198,y,75,false,()->{pending=null;confirm=true;});
    }

    void clip(int x,int y,int right,int bottom) {
        g.enableScissor(Math.round(x*scale),Math.round(y*scale),Math.round(right*scale),Math.round(bottom*scale));
    }
    private void preview(float tick) {
        int x=left+5,size=right-x-4, end=bottom-22;
        band(target.getName().getString()+"    #"+target.getId(),x,28,size);
        var gun=tab==4 && !weapons().isEmpty()?params.shots.get(ammo):null;
        if (gun==null) previewShot.reset();
        if (canSprint()) {
            button(sprintVisible?(tab==1?"挡位曲线":"静态模型"):"百米加速",x+size-63,27,63,false,
                    ()->{sprintVisible=!sprintVisible; if(sprintVisible) sprint.restart();else sprint.close();});
            if (sprintVisible) { sprintPreview(tick,x,size,end); return; }
        }
        if (roadMode()) {
            drivingPreview(tick,x,size,end);
            return;
        }
        if(tab==6 || tab==7) end-=54;
        if(tab==7)g.fill(x,44,x+size,end,dark?0xff19283d:0xffdce6ee);
        if (tab==1 || tab==3 || gun!=null) end-=54;
        if (gun!=null) text("空格试射",x+size-47,32,0xff123f61,46);
        g.flush();
        clip(x,44,x+size,end);
        var bounds=target.getBoundingBox();
        float span=(float)Math.max(Math.max(bounds.getXsize(),bounds.getZsize()),target.getBbWidth()*1.6);
        float factor=Math.min(size*(gun==null?.94f:.87f),(end-44)*1.18f)/Math.max(2,span)*zoom;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x+size*(gun==null?.46f:.48f),44+(end-44)*.54f,gun==null?140:225);
        // Compress view-space depth before the orbit transform; local model scale must stay uniform.
        if (gun!=null) pose.last().pose().scale(1,1,previewShot.depthScale(factor));
        PreviewLighting.scale(pose,factor);
        pose.mulPose(Axis.XP.rotationDegrees(gun==null?pitch:Mth.clamp(pitch,5,80)));
        pose.mulPose(Axis.YP.rotationDegrees(gun==null?yaw:yaw+target.getYRot()));
        pose.translate(0,-target.getBbHeight()*.4,0);
        org.joml.Matrix4f projection;
        try {
            if (gun!=null) {
                previewShot.floor(g,target,span);
                previewShot.pose(pose,target,weapon(),ammo,gun,draft,tick);
            }
            projection=new org.joml.Matrix4f(pose.last().pose());
            PreviewLighting.render(g,target,pose,tick,tab==7 && dark?0x500050:15728880);
        } finally {
            BarrelMotion.endPreview();
            pose.popPose();
            g.disableScissor();
        }
        if(tab==6 || tab==7) kitPreview(x,end,size,projection,tick,factor);
        if (tab==3) {
            clip(x,44,x+size,end);
            try { armor.draw(g,target,projection,scale,x,x+size,end,mx,my,val("hp")); }
            finally { g.disableScissor(); }
        }
        if (tab==5) {
            pose.pushPose(); pose.translate(0,0,300);
            try {
                var seats=target.computed().seats();
                for (int i=0;i<seats.size();i++) {
                    int index=i;
                    var point=target.getSeatTransform(i,tick).getTranslation(new Vector3d());
                    Vec3 pos=new Vec3(point.x,point.y,point.z);
                    String k="s"+i+".seat";
                    pos=pos.add(offset(k,tick,true));
                    marker(projection,pos,""+(i+1),i==seat,()->enterSeat(index,0),end);
                }
                var s=seats.get(seat);
                String key="s"+seat+".";
                if (val(key+"boarding")==1) marker(projection,target.position().add(offset(key+"entry",tick,false)),
                        "上",true,()->focus=key+"entryX",end);
                if (s.getCameraPos()!=null) {
                    var c=s.getCameraPos();
                    marker(projection,anchor(c.getPosition().isBlank()?c.getZoomPosition():c.getPosition(),key+"view",tick),
                            "眼",false,()->enterSeat(seat,c.getPosition().isBlank()?1:0),end);
                    marker(projection,anchor(c.getThirdPersonPosition(),key+"chase",tick),
                            "镜",false,()->enterSeat(seat,2),end);
                }
                if (s.getDismountInfo()!=null) marker(projection,anchor(s.getDismountInfo().getPosition(),key+"exit",tick),
                        "下",false,()->focus=key+"exitX",end);
            } finally { pose.popPose(); }
        }
        if (gun!=null) {
            clip(x,44,x+size,end);
            try { previewShot.effects(g,projection,scale,factor,target,weapon(),gun,draft,tick); }
            finally { g.disableScissor(); }
            g.pose().pushPose();g.pose().translate(0,0,550);
            String label=previewShot.physicsLabel();
            g.fill(x+3,47,x+12+font.width(label),61,0xdaf6f9fb);
            text(label,x+7,50,INK,size-12);
            g.pose().popPose();
            fireControls(x,end,size,gun);
        }
        if (tab==1) curve(x,end,size);
        if (tab==3) {
            simulate(x,end,size);
            text("模拟攻击 · 不含标签及脚本",x+size-126,32,0xff123f61,124);
        }
        text(tab==3?"左键攻击 · 拖动旋转 · 不影响真车":tab==5?"点击座位编号进入视角 · 拖动旋转":"拖动旋转   滚轮缩放",x+6,bottom-12,INK,size-66);
        button("复位",x+size-48,bottom-18,44,false,()->{yaw=38;pitch=18;zoom=1;});
    }
    private static String seconds(double t) {
        return Double.isFinite(t)?String.format(Locale.ROOT,"%.2f s",t):"—";
    }
    private void sprintPreview(float tick,int x,int size,int end) {
        sprint.update(target,draft,params.defaults);
        int top=46,baseY=end-93;
        g.fillGradient(x,top,x+size,baseY,0xffb0d1e9,0xfff1f5f8);
        var bounds=target.getBoundingBox();
        float span=(float)Math.max(Math.max(bounds.getXsize(),bounds.getZsize()),target.getBbWidth()*1.5);
        g.flush();
        clip(x,top,x+size,baseY);
        try { sprint.draw(g,target,x,size,baseY,span,zoom,pitch,yaw,tick); }
        finally { g.disableScissor(); }
        var frame=sprint.frame;
        g.pose().pushPose();g.pose().translate(0,0,520);
        g.fill(x+3,top+3,x+size-3,top+22,0xf0f9fcff);
        text("0–100 m",x+7,top+9,BLUE,48);
        if (frame!=null) {
            var gauge=frame.gauge();
            center(one(frame.kmh())+" km/h",x+48,top+9,65,INK);
            center("D"+gauge.gear()+(gauge.shifting()?" ↑":""),x+113,top+9,29,BLUE);
            center(gauge.rpm()+" RPM",x+142,top+9,size-205,INK);
            text(seconds(sprint.position()),x+size-57,top+9,INK,54);
            int length=(int)((size-6)*Math.min(1,gauge.rpm()/val("red")));
            g.fill(x+3,top+21,x+3+length,top+23,gauge.rpm()>.92*val("red")?RED:BLUE);
        } else center(sprint.message(),x,(baseY+top)/2,size,INK);
        g.pose().popPose();
        g.fill(x,baseY,x+size,end,WHITE);
        double meters=frame==null?0:frame.distance();
        double[] distances={meters,sprint.stockDistance()};
        int left=x+31, width=size-137;
        for (int i=0;i<2;i++) {
            int y=baseY+5+i*14;
            int color=i==0?BLUE:MUTED;
            text(i==0?"当前":"原厂",x+5,y,color,26);
            g.fill(left,y+1,left+width,y+9,0xffe2e9ef);
            int fill=(int)Math.round(width*Mth.clamp(distances[i]/100,0,1));
            g.fill(left,y+1,left+fill,y+9,i==0?0xff4caaec:0xff91a3b5);
            for(int n=1;n<10;n++) g.fill(left+n*width/10,y+1,left+n*width/10+1,y+9,0x99ffffff);
            text(Double.isFinite(distances[i])?one(distances[i])+" m":"—",left+width+5,y,color,47);
            double elapsed=i==0?sprint.split(3):sprint.stockTime();
            text(seconds(elapsed),x+size-52,y,color,51);
        }
        for (int i=0;i<4;i++) {
            int a=x+size*i/4,b=x+size*(i+1)/4;
            double t=sprint.split(i);
            g.fill(a+2,baseY+33,b-1,baseY+47,meters>=(i+1)*25?SKY:0xffe9eff4);
            center((i+1)*25+"m  "+seconds(t),a,baseY+36,b-a,INK);
        }
        timelineX=x+6; timelineWidth=size-12;
        int pos=timelineX+(int)(sprint.progress()*timelineWidth);
        g.fill(timelineX,baseY+55,timelineX+timelineWidth,baseY+58,0xffc6d1dd);
        g.fill(timelineX,baseY+55,pos,baseY+58,BLUE);
        box(pos-2,baseY+51,5,11,GOLD);
        hits.add(new HitArea(x,baseY+48,size,16,()->{scrubbing=true;sprint.seek((mx-timelineX)/(double)timelineWidth);},""));
        int y=baseY+69;
        button(sprint.ended()?"重播":sprint.paused?"继续":"暂停",x+4,y,43,sprint.paused,sprint::toggle);
        button("重跑",x+50,y,43,false,sprint::restart);
        button(sprint.slow?"0.5 倍":"1 倍速",x+96,y,49,sprint.slow,()->sprint.slow=!sprint.slow);
        double diff=sprint.split(3)-sprint.stockTime();
        if (Double.isFinite(diff)) diff=(Math.round(sprint.split(3)*100)-Math.round(sprint.stockTime()*100))/100d;
        String note=sprint.message();
        if (Double.isFinite(diff)) note=Math.abs(diff)<.005?"与原厂相同":(diff<0?"快于原厂 ":"慢于原厂 ")+seconds(Math.abs(diff));
        center(note,x+148,y+5,size-150,diff<-.005?GREEN:diff>.005?RED:INK);
        text("百米加速   拖动旋转   空格暂停",x+5,bottom-12,INK,size-60);
        button("复位",x+size-48,bottom-18,44,false,()->{yaw=38;pitch=18;zoom=1;});
    }

    private void drivingPreview(float tick,int x,int size,int end) {
        drive.update(target,draft);
        var routes=DriveCourse.CHASSIS;
        for (int i=0;i<routes.length;i++) {
            var route=routes[i];
            int start=i*size/routes.length;
            button(route.title,x+start,46,(i+1)*size/routes.length-start-1,route==drive.course,()->drive.changeCourse(route));
        }
        int top=65,base=end-77;
        g.fillGradient(x,top,x+size,base,0xffaaccdf,0xffeef3ee);
        var bounds=target.getBoundingBox();
        float span=(float)Math.max(Math.max(bounds.getXsize(),bounds.getZsize()),target.getBbWidth()*1.5);
        g.flush();
        clip(x,top,x+size,base);
        try { drive.draw(g,target,x,size,base,span,zoom,pitch,yaw,tick); }
        finally { g.disableScissor(); }
        var frame=drive.frame;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(0,0,520);
        g.fill(x+3,top+3,x+size-3,top+20,0xeaf6faff);
        String speed=frame==null?"--":one(frame.kmh());
        String tilt=frame==null?"": "俯仰 "+one(frame.pitch())+"°   侧倾 "+one(frame.roll())+"°";
        text(speed+" km/h",x+8,top+8,BLUE,68);
        center(tilt,x+70,top+8,size-138,INK);
        text(drive.message(),x+size-64,top+8,MUTED,61);
        if (frame==null) center(drive.message().equals("无法演算")?"当前车型无法装配底盘":"正在计算接地…",x,(base+top)/2,size,INK);
        if (frame!=null) {
            g.fill(x+3,base-18,x+size-3,base-2,0xeaf6faff);
            String measurement=drive.course==DriveCourse.STOP && frame.brakingDistance()>=0
                    ?"制动距离 "+one(frame.brakingDistance())+" m":"行程 "+one(frame.distance())+" m";
            text(measurement,x+8,base-14,INK,size/3-3);
            center("接地 "+frame.contacts()+" / "+drive.wheelCount(),x+size/3,base-14,size/3,BLUE);
            center("压缩 "+one(100*frame.compression())+" cm",x+2*size/3,base-14,size/3,INK);
        }
        pose.popPose();

        g.fill(x,base,x+size,end,WHITE);
        int half=(size-10)/2,y=base+4;
        button("−",x+4,y,17,false,()->drive.speedBy(-5));
        center("目标 "+drive.speed+" km/h",x+22,y+5,half-36,INK);
        button("+",x+half-14,y,17,false,()->drive.speedBy(5));
        button("−",x+size-half-4,y,17,false,()->drive.levelBy(-1));
        center(drive.course.setting(drive.strength),x+size-half+14,y+5,half-36,INK);
        button("+",x+size-21,y,17,false,()->drive.levelBy(1));

        timelineX=x+6;timelineWidth=size-12;
        int pos=timelineX+(int)(drive.progress()*timelineWidth);
        int zero=base+45;
        g.fill(timelineX,base+24,timelineX+timelineWidth,zero+1,0xffe8eff4);
        for (int i=0;i<timelineWidth;i+=2) {
            var sample=drive.at(i/(double)timelineWidth);
            if (sample==null) break;
            double value=switch (drive.course) {
                case HILLS -> sample.root().y/7;
                case TWIST -> Math.abs(sample.roll())/14;
                case BUMPS -> sample.compression()/.22;
                case SLALOM -> Math.abs(sample.root().x)/5;
                case STOP -> sample.kmh()/Math.max(1,drive.speed);
                case SPRINT -> sample.distance()/100;
            };
            int h=(int)Mth.clamp(value*19,0,19),xx=timelineX+i;
            g.fill(xx,zero-h,xx+2,zero+1,xx<pos?0xff92cdf7:0xffc8d6df);
            g.fill(xx,zero-h,xx+2,zero-h+1,xx<pos?BLUE:EDGE);
        }
        box(pos-2,base+23,5,25,GOLD);
        hits.add(new HitArea(x,base+22,size,27,()->{scrubbing=true;drive.seek((mx-timelineX)/(double)timelineWidth);},""));
        y=base+53;
        button(drive.ended()?"重播":drive.paused?"继续":"暂停",x+4,y,45,drive.paused,drive::toggle);
        button("重跑",x+51,y,44,false,drive::restart);
        button(drive.slow?"0.5 倍":"1 倍速",x+97,y,48,drive.slow,()->drive.slow=!drive.slow);
        String axis=switch (drive.course) {
            case HILLS -> "高度"; case TWIST -> "侧倾"; case BUMPS -> "压缩";
            case SLALOM -> "偏移"; case STOP -> "速度"; case SPRINT -> "里程";
        };
        center(axis+"曲线   "+one(drive.position())+" / "+one(drive.duration())+" s",x+146,y+5,size-147,INK);
        text("拖动旋转   滚轮缩放   空格暂停",x+5,bottom-12,INK,size-60);
        button("复位",x+size-48,bottom-18,44,false,()->{yaw=38;pitch=18;zoom=1;});
    }
    private static String one(double n) { return fmt(Math.round(n*10)/10d); }

    private void fireControls(int x,int y,int size,Recoil.Profile gun) {
        g.fill(x,y,x+size,y+52,WHITE);
        int cell=(size-6)/5;
        int bx=x+3;
        button("单发试射",bx,y+3,cell-1,previewShot.running() && !previewShot.burst(),()->fire(1));
        button("三连发",bx+cell,y+3,cell-1,previewShot.running() && previewShot.burst(),()->fire(3));
        button(previewShot.slow()?"0.25 倍":"1 倍速",bx+cell*2,y+3,cell-1,previewShot.slow(),previewShot::speed);
        button(previewShot.paused()?"继续":"暂停",bx+cell*3,y+3,cell-1,previewShot.paused(),previewShot::pause);
        button(previewShot.audible()?"有声":"静音",bx+cell*4,y+3,cell-1,!previewShot.audible(),previewShot::audio);
        int bar=size-56;
        timelineX=x+6; timelineWidth=bar;
        int pos=timelineX+(int)(previewShot.progress()*bar);
        g.fill(timelineX,y+26,timelineX+bar,y+29,0xffc6d1dd);
        g.fill(timelineX,y+26,pos,y+29,BLUE);
        box(pos-2,y+23,6,9,GOLD);
        text(fmt(previewShot.time())+" s",x+size-44,y+24,MUTED,43);
        hits.add(new HitArea(x+3,y+21,bar+7,13,()->{
            if (!previewShot.running() && previewShot.time()==0) fire(1);
            scrubbing=true;
            previewShot.seek((mx-timelineX)/(double)timelineWidth);
        },""));
        double impulse=gun.impulse(draft,ammo);
        String detail=gun.bone().isEmpty()?"": "   后退 "+fmt(Math.round(previewShot.travel()*1000)/10d)+" cm";
        String flash=ammo+"flash";
        if (draft.containsKey(flash)) {
            button(val(flash)>0?"火光 开":"火光 关",x+size-56,y+34,52,val(flash)>0,
                    ()->change(flash,1-val(flash)));
        }
        text("预计冲量 "+Math.round(impulse)+" N·s"+detail,x+5,y+38,INK,size-63);
    }

    private void fire(int count) {
        var gun=params.shots.get(ammo);
        if (gun==null || weapons().isEmpty()) return;
        previewShot.fire(ammo,count,val(ammo+"rpm")*gun.rate());
        status="独立试射 · 不扣弹，不修改存档";
    }

    private Vec3 anchor(String bone,String key,float tick) {
        if (bone.isBlank()) return null;
        var pos=target.getBonePosition(bone,tick);
        return pos==null?null:pos.add(offset(key,tick,false));
    }
    private Vec3 offset(String key,float tick,boolean delta) {
        var p=new Vector3d();
        for (int i=0;i<3;i++) {
            String axis=key+"XYZ".charAt(i);
            p.setComponent(i,val(axis)-(delta?Tuning.read(target,axis,0):0));
        }
        target.getVehicleTransform(tick).transformDirection(p);
        return new Vec3(p.x,p.y,p.z);
    }
    private void marker(org.joml.Matrix4f mat,Vec3 world,String label,boolean active,Runnable click,int end) {
        if (world==null) return;
        var v=world.subtract(target.position());
        var screen=mat.transformPosition(new Vector3f((float)v.x,(float)v.y,(float)v.z));
        int x=(int)(screen.x/scale)-8,y=(int)(screen.y/scale)-8;
        if (x>left+5 && x<right-21 && y>44 && y<end-16) {
            box(x,y,16,16,active?GOLD:SKY);
            center(label,x,y+4,16,INK);
            hits.add(new HitArea(x,y,16,16,click,""));
        }
    }
    private void curve(int x,int y,int size) {
        int count=(int)val(direction);
        g.fill(x,y,x+size,y+52,0xeef8fbff);
        text("逐挡换挡车速  km/h",x+4,y+3,INK,size-8);
        if (count<1) return;
        double max=1;
        for (int i=1;i<=count;i++) max=Math.max(max,val(direction+i+".speed"));
        int step=(size-12)/count,prev=0;
        for (int i=1;i<=count;i++) {
            int value=(int)(22*val(direction+i+".speed")/max);
            for (int j=0;j<step;j++) {
                int xx=x+6+(i-1)*step+j,yy=y+36-prev-(value-prev)*j/step;
                g.fill(xx,yy,xx+1,y+37,0xffcde7f7); g.fill(xx,yy,xx+1,yy+2,BLUE);
            }
            center(direction+i,x+6+(i-1)*step,y+40,step,INK);
            prev=value;
        }
    }
    private void simulate(int x,int y,int size) {
        g.fill(x,y,x+size,y+52,WHITE);
        var zones=List.of("front","side","rear","roof");
        int idx=zones.indexOf(zone);
        var directions=List.of("正面","侧面","背面","顶部");
        button(directions.get(idx),x+3,y+3,41,true,()->{
            int next=(idx+1)%4;
            zone=zones.get(next);
            yaw=target.getYRot()+next%3*90;
            pitch=next==3?78:7;
        });
        button(kind.equals("projectile")?"弹丸":kind.equals("blast")?"爆炸":"火焰",x+47,y+3,41,false,
                ()->kind=kind.equals("projectile")?"blast":kind.equals("blast")?"fire":"projectile");
        button("−",x+91,y+3,17,false,()->shot=Math.max(10,shot-10));
        center(shot+" HP",x+109,y+8,49,INK);
        button("+",x+159,y+3,17,false,()->shot=Math.min(9990,shot+10));
        button(armor.audible?"有声":"静音",x+179,y+3,39,false,()->armor.audible=!armor.audible);
        button("重置血量",x+221,y+3,size-225,false,()->{armor.reset(val("hp"));status="已重置模拟血量";});
        var hit=armor.hover!=null?armor.hover:armor.last;
        String info=hit==null?"点击车体攻击 · 拖动旋转":directions.get(zones.indexOf(hit.zone()))+" / "+hit.part()+"   入射角 "+hit.angle()+"°";
        text(info,x+5,y+25,INK,size-10);
        String damage=armor.last==null?"预计扣血 "+fmt(params.simulate(draft,shot,hit==null?zone:hit.zone(),kind))
                :"上次扣血 "+one(armor.damage);
        text(damage+"   模拟剩余 "+one(armor.remaining)+" HP"+armor.componentInfo(),x+5,y+39,RED,size-10);
        int length=(int)((size-4)*armor.remaining/Math.max(1,val("hp")));
        g.fill(x+2,y+50,x+size-2,y+52,0xffe0e3e8);
        g.fill(x+2,y+50,x+2+length,y+52,GREEN);
    }

    private void edit(Field f) {
        number=new EditBox(font,0,0,40,11,Component.literal(f.label()));
        number.setBordered(false); number.setTextColor(INK); number.setMaxLength(12);
        number.setFilter(s->s.matches("-?[0-9]*\\.?[0-9]*"));
        number.setValue(fmt(val(f.key()))); number.setFocused(true);
        number.setHighlightPos(0);
        status=f.label()+"   "+fmt(f.min())+" ~ "+fmt(f.max())+" "+f.unit();
    }
    private boolean commit() {
        if (number==null) return true;
        try {
            double n=Double.parseDouble(number.getValue());
            if (number.getValue().equals(fmt(val(focus)))) { number=null; return true; }
            if (params.fields.get(focus).accepts(n)) {
                change(focus,n); number=null; return true;
            }
        } catch (NumberFormatException ignored) {}
        status="数值无效，请检查范围或按 Esc 取消";
        return false;
    }
    // Power, torque at redline and specific power are three views of the same SBW force budget.
    private static void derive(Map<String,Double> m) {
        if (!m.containsKey("calc.kw")) return;
        double kw=m.get("mass")*m.get("e.Acceleration")*m.get(FORWARD)/9;
        m.put("calc.kw",kw);
        m.put("calc.nm",kw*9549.2966/m.get("red"));
        m.put("calc.ratio",kw/m.get("mass"));
    }
    private void change(String key,double n) {
        if (key.startsWith("calc.")) {
            double kw=switch(key) {
                case "calc.ratio" -> n*val("mass");
                case "calc.nm" -> n*val("red")/9549.2966;
                default -> n;
            };
            double acceleration=kw*9/(val("mass")*val(FORWARD));
            if (!params.fields.get("e.Acceleration").accepts(acceleration)) {
                status="对应加速度超出 0.1–40 m/s²"; return;
            }
            draft.put("e.Acceleration",acceleration);
        }
        double old=val(key);
        draft.put(key,n);
        if (key.equals("F") || key.equals("R")) { direction=key; spread(false); }
        if (key.equals(FORWARD) || key.equals(REVERSE)) {
            String dir=key.equals(FORWARD)?"F":"R";
            for (int i=1;i<=val(dir);i++) {
                String k=dir+i+".speed";
                draft.put(k,Math.max(.51,val(k)*n/old));
            }
        }
        if (key.equals("red")) {
            for (String dir:List.of("F","R")) for (int i=1;i<=val(dir);i++) {
                String k=dir+i+".rpm";
                draft.put(k,Mth.clamp(val(k)*n/old,101,n));
            }
        }
        if (key.equals("maxHp") && val("hp")>n) draft.put("hp",n);
        derive(draft);
        status=params.fields.get(key).label()+"   "+fmt(n);
    }
    private void spread(boolean geometric) {
        int count=(int)val(direction);
        double top=val(direction.equals("F")?FORWARD:REVERSE);
        for (int i=1;i<=count;i++) {
            double first=Math.max(.51,top/count);
            double t=count==1?1:(i-1)/(double)(count-1);
            double speed=geometric?first*Math.pow(top/first,t):first+(top-first)*t;
            draft.put(direction+i+".speed",speed);
        }
    }
    private void adjust(String k,int by) {
        var f=params.fields.get(k);
        double n=Mth.clamp(val(k)+f.step()*by,f.min(),f.max());
        if (k.endsWith(".Frequency") && n<.6) n=by>0?.6:0;
        change(k,Math.round(n*100000d)/100000d);
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        mx=(int)(x/scale); my=(int)(y/scale);
        if (insideSeat()) {
            for (var hit:hits) if (hit.inside(mx,my)) {hit.action.run();return true;}
            rotating=button==0;
            return true;
        }
        if (quick && service==null && spawn!=null && !spawn.click())return true;
        if (!commit()) return true;
        if (quick || target==null) {
            if(button!=0)return true;
            for(var hit:hits)if(hit.inside(mx,my)){hit.action.run();return true;}
            if(quick && spawn!=null)spawn.press(mx,my);
            return true;
        }
        if (!confirm && mx>9 && mx<left && my>=27 && my<=47) { search.setFocused(true); return true; }
        search.setFocused(false);
        for (var hit:hits) if (hit.inside(mx,my)) { hit.action.run();return true; }
        rotating=!confirm && mx>left && mx<right && my>43 && my<bottom;
        aiming=rotating && button==0 && tab==3 && target!=null && armor.contains(x/scale,y/scale);
        pressX=x;pressY=y;
        return true;
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (insideSeat()) { if (rotating) cockpit.drag(dx/scale,dy/scale); return true; }
        if(quick && spawn!=null){spawn.drag(dx/scale,dy/scale);return true;}
        if(lampDrag && tab==7) moveLamp(dx,dy);
        else if (scrubbing && sprintMode()) sprint.seek((x/scale-timelineX)/timelineWidth);
        else if (scrubbing && roadMode()) drive.seek((x/scale-timelineX)/timelineWidth);
        else if (scrubbing) previewShot.seek((x/scale-timelineX)/timelineWidth);
        else if (rotating) {
            if (aiming && Math.hypot(x-pressX,y-pressY)<3*scale) return true;
            aiming=false; yaw+=dx/scale; pitch=Mth.clamp(pitch+(float)(dy/scale),-80,80); }
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        if (aiming && !confirm && tab==3 && button==0 && Math.hypot(x-pressX,y-pressY)<3*scale) {
            status=armor.attack(target,params,draft,x/scale,y/scale,shot,kind);
            if (armor.last!=null) zone=armor.last.zone();
        }
        if(spawn!=null)spawn.release();
        lampDrag=aiming=rotating=scrubbing=false;
        return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double delta) {
        if(quick){if(spawn!=null)spawn.scroll(x/scale,y/scale,delta);return true;}
        if (target==null || insideSeat() || confirm || !commit()) return true;
        int sign=delta>0?1:-1;
        if (tab>=8) { if(x/scale>right) scroll=Mth.clamp(scroll-sign*3,0,maxScroll);else detailScroll=Math.max(0,detailScroll-sign*2);return true; }
        if (x/scale>right) {
            if (!hasControlDown()) for (var hit:hits)
                if (!hit.key.isEmpty() && x/scale>=hit.x+hit.w-80 && hit.inside(x/scale,y/scale)) {
                    adjust(hit.key,sign); return true;
                }
            scroll=Mth.clamp(scroll-sign*38,0,maxScroll);
        } else if (x/scale>left) zoom=Mth.clamp(zoom*(sign>0?1.12f:.89f),.25f,4f);
        return true;
    }
    @Override public boolean charTyped(char c,int mods) {
        if (quick)return service==null && spawn!=null && spawn.type(c,mods);
        if(target==null)return true;
        if (number!=null) return number.charTyped(c,mods);
        return search.isFocused() && search.charTyped(c,mods);
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(quick || target==null){
            if(quick && service==null && spawn!=null && spawn.key(key,scan,mods))return true;
            if(key==GLFW.GLFW_KEY_ESCAPE)onClose();
            return true;
        }
        if (insideSeat()) {
            if (key==GLFW.GLFW_KEY_ESCAPE) exitSeat();
            if (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT) {
                seat(key==GLFW.GLFW_KEY_LEFT?-1:1);
                cockpit.enter(0);
            }
            return true;
        }
        if (key==GLFW.GLFW_KEY_ESCAPE) {
            if (confirm) { confirm=false;pending=null; }
            else if (number!=null) number=null;
            else if (search.isFocused()) search.setFocused(false);
            else onClose();
            return true;
        }
        if (key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER) { commit();search.setFocused(false);return true; }
        if (number!=null) return number.keyPressed(key,scan,mods);
        if (search.isFocused()) return search.keyPressed(key,scan,mods);
        if (key==GLFW.GLFW_KEY_SPACE && sprintMode() && !confirm) sprint.toggle();
        if (key==GLFW.GLFW_KEY_SPACE && roadMode() && !confirm) drive.toggle();
        if (key==GLFW.GLFW_KEY_SPACE && tab==4 && target!=null && !confirm) fire(1);
        if (key==GLFW.GLFW_KEY_R && target!=null && !confirm) { if(hasShiftDown()) action(Action.REDO);else undo(); }
        return true;
    }
}
