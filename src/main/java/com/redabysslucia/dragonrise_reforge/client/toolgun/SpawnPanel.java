package com.redabysslucia.dragonrise_reforge.client.toolgun;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.redabysslucia.dragonrise_reforge.entities.ArmedNpc;
import com.redabysslucia.dragonrise_reforge.toolgun.SpawnRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import static com.redabysslucia.dragonrise_reforge.client.toolgun.ToolScreen.*;

final class SpawnPanel {
    private record Entry(EntityType<?> type,ResourceLocation id,String name,boolean vehicle,String reason) {}
    private record Row(String label,String path,String key,Tag tag,int depth) {}
    private static final List<Entry> catalog=new ArrayList<>();
    private static final Deque<EntityType<?>> remaining=new ArrayDeque<>();
    private static final Map<String,String> LABELS=Map.ofEntries(
            Map.entry("LeftWheelHealth","左轮组生命"),Map.entry("RightWheelHealth","右轮组生命"),
            Map.entry("MainEngineHealth","主引擎生命"),Map.entry("SubEngineHealth","副引擎生命"),
            Map.entry("Locked","锁定车辆"),Map.entry("Health","生命值"),Map.entry("NoAI","禁用 AI"),Map.entry("CustomName","自定义名称"),
            Map.entry("Silent","静音"),Map.entry("Glowing","发光轮廓"),Map.entry("Invulnerable","无敌"),
            Map.entry("NoGravity","无重力"),Map.entry("CustomNameVisible","始终显示名称"),Map.entry("Age","年龄（刻）"),
            Map.entry("PersistenceRequired","保持存在"),Map.entry("IsBaby","幼体"),Map.entry("LeftHanded","左利手"),
            Map.entry("CanPickUpLoot","拾取物品"),Map.entry("Sitting","坐下"),Map.entry("IsSitting","坐下"),
            Map.entry("DrSpreadMultiplier","散布倍率"),Map.entry("DrDamageMultiplier","伤害倍率"),
            Map.entry("DrAvoidAircraft","规避飞行器"),Map.entry("Tags.dr_hold","原地坚守"),
            Map.entry("Tags.dr_passive","停火"),Map.entry("Tags.dr_aggressive","主动攻击"),
            Map.entry("Tags.dr_no_retreat","禁止撤退"),Map.entry("Tags.dr_no_reinforcement","禁止增援"),
            Map.entry("Tags.dr_no_drop","禁止掉落"));
    private final Minecraft mc=Minecraft.getInstance();
    private final ToolScreen ui;
    private final Map<String,String> edits=new LinkedHashMap<>();
    private final List<Row> common=new ArrayList<>(),tree=new ArrayList<>();
    private final Set<String> collapsed=new HashSet<>();
    private EditBox search,filter,value;
    private Entry selected;
    private Entity preview;
    private CompoundTag base;
    private Row editing;
    private String message="",problem="",renderError="";
    private int side,edge,start,limit,offset,maxOffset,top,bottom;
    private boolean raw,drag,restored,serverTemplate;
    private int inspectDelay;
    void template(com.redabysslucia.dragonrise_reforge.toolgun.SpawnTool.Template packet){
        if(selected==null || preview==null || !selected.id.equals(packet.type()) || packet.data()==null)return;
        base=packet.data();
        serverTemplate=true;
        refreshRows();
    }
    private void refreshRows(){
        common.clear();tree.clear();
        for(String k:SpawnRules.TERRORIST)addCommon(k);
        for(String k:SpawnRules.COMMON)addCommon(k);
        if(preview instanceof ArmedNpc)for(String flag:SpawnRules.FLAGS)addCommon("Tags."+flag);
        rows(base,"",0);
    }
    private float yaw=34,pitch=14,zoom=1,vehicleSpan;

    static void clearCatalog(){catalog.clear();remaining.clear();}
    SpawnPanel(ToolScreen screen) {
        ui=screen;
        if(catalog.isEmpty() && remaining.isEmpty())remaining.addAll(ForgeRegistries.ENTITY_TYPES.getValues());
        resize();
    }
    private EditBox input(String prompt,int length){
        EditBox b=new EditBox(mc.font,0,0,100,13,Component.literal(prompt));
        b.setBordered(false);b.setTextColor(INK);b.setMaxLength(length);return b;
    }
    void resize(){
        if(search==null){
            search=input("实体名称或注册 ID",100);
            search.setResponder(s->start=0);
            filter=input("筛选 NBT",100);
            filter.setResponder(s->offset=0);
        }
        drag=false;
    }
    void tick(){
        search.tick();filter.tick();if(value!=null)value.tick();
        if(inspectDelay>0 && --inspectDelay==0 && selected!=null && preview!=null && problem.isEmpty())
            com.redabysslucia.dragonrise_reforge.network.ModNetwork.PACKET_HANDLER.sendToServer(
                    new com.redabysslucia.dragonrise_reforge.toolgun.SpawnTool.Inspect(selected.id));
        if(!remaining.isEmpty()){
            // Probe untracked instances in small batches. No namespace or name heuristics for vehicle subclasses.
            long until=System.nanoTime()+4_000_000L;
            for(int i=0;i<28 && !remaining.isEmpty();i++){
                EntityType<?> type=remaining.removeFirst();
                var id=ForgeRegistries.ENTITY_TYPES.getKey(type);
                if(id==null)continue;
                boolean vehicle=false;String reason=SpawnRules.unavailable(type);
                String name=id.getPath();
                try {
                    name=type.getDescription().getString();
                    if(type!=EntityType.PLAYER && type!=EntityType.FISHING_BOBBER){
                        var candidate=type.create(mc.level);
                        vehicle=candidate instanceof VehicleEntity;
                        if(candidate==null)reason="构造器未返回实例";
                        if(candidate instanceof ItemEntity item && item.getItem().isEmpty())reason="物品实体需要指定物品";
                    }
                }catch(RuntimeException | LinkageError ex){reason="客户端无法独立构造此实体";}
                catalog.add(new Entry(type,id,name,vehicle,reason));
                if(System.nanoTime()>until)break;
            }
            catalog.sort(Comparator.comparing((Entry e)->!e.vehicle).thenComparing(e->e.id.toString()));
        }
        if(selected==null && !catalog.isEmpty()){
            if(ToolClient.armed!=null && !restored){
                var saved=catalog.stream().filter(e->e.id.equals(ToolClient.armed.type())).findFirst();
                if(saved.isPresent()){choose(saved.get());edits.putAll(ToolClient.armed.edits());restored=true;}
                else if(remaining.isEmpty())restored=true;
            } else if(catalog.get(0).vehicle || remaining.isEmpty())choose(catalog.get(0));
        }
    }

    private void choose(Entry entry){
        selected=entry;restored=true;preview=null;base=null;
        editing=null;value=null;offset=0;edits.clear();collapsed.clear();tree.clear();common.clear();
        yaw=34;pitch=14;zoom=1;vehicleSpan=0;
        serverTemplate=false;inspectDelay=3;
        problem=entry.reason;message=renderError="";filter.setValue("");
        if(!problem.isEmpty())return;
        try {
            preview=entry.type.create(mc.level);
            if(preview==null){problem="无法创建实体";return;}
            preview.moveTo(mc.player.getX(),mc.player.getY(),mc.player.getZ(),0,0);
            preview.setOldPosAndRot();
            if(preview instanceof VehicleEntity car){
                car.updateOBB();
                var size=car.getBoundingBox();
                for(var part:car.getOBBs())for(var corner:part.getVertices()){
                    if(corner.isFinite())size=size.minmax(new net.minecraft.world.phys.AABB(corner.x,corner.y,corner.z,corner.x,corner.y,corner.z));
                }
                vehicleSpan=(float)Math.max(size.getXsize(),size.getZsize());
            }
            base=SpawnRules.snapshot(preview);
            refreshRows();
        }catch(RuntimeException | LinkageError ex){problem="此实体无法独立预览或读取 NBT";}
    }
    private void addCommon(String key){
        if(SpawnRules.rule(preview,base,key)!=null)common.add(new Row(LABELS.getOrDefault(key,key),key,key,base.get(key),0));
    }
    private void rows(Tag parent,String prefix,int depth){
        if(parent instanceof CompoundTag compound){
            for(String name:new TreeSet<>(compound.getAllKeys())){
                String path=prefix.isEmpty()?name:prefix+"."+name;
                String key=prefix.isEmpty() && !name.contains(".")?name:"";
                if(prefix.startsWith("Attributes.") && name.equals("Base"))key="Attributes."+compound.getString("Name");
                addRow(name,path,key,compound.get(name),depth);
            }
        } else if(parent instanceof CollectionTag<?> list){
            for(int i=0;i<list.size();i++){
                String path=prefix+"."+i;
                String key=prefix.equals("HandDropChances") || prefix.equals("ArmorDropChances") || prefix.startsWith("Pose.")?path:"";
                addRow("["+i+"]",path,key,list.get(i),depth);
            }
        }
    }
    private void addRow(String label,String path,String key,Tag tag,int depth){
        tree.add(new Row(label,path,key,tag,depth));
        if(!collapsed.contains(path))rows(tag,path,depth+1);
    }
    private void toggle(Row row) {
        if(!collapsed.add(row.path))collapsed.remove(row.path);
        tree.clear();rows(base,"",0);
    }
    private static boolean branch(Tag tag){return tag instanceof CompoundTag || tag instanceof CollectionTag<?>;}
    private SpawnRules.Rule rule(Row row){return row.key.isEmpty()?null:SpawnRules.rule(preview,base,row.key);}
    private String text(Row r) {
        if(edits.containsKey(r.key))return edits.get(r.key);
        if(r.tag instanceof CompoundTag compound)return "{"+compound.size()+"}";
        if(r.tag instanceof CollectionTag<?> list)return "["+list.size()+"]";
        return rule(r)==null?r.tag.getAsString():SpawnRules.initial(preview,base,r.key);
    }
    private static String typeName(int id){
        return switch(id){
            case Tag.TAG_BYTE -> "Byte";
            case Tag.TAG_SHORT -> "Short";
            case Tag.TAG_INT -> "Int";
            case Tag.TAG_LONG -> "Long";
            case Tag.TAG_FLOAT -> "Float";
            case Tag.TAG_DOUBLE -> "Double";
            case Tag.TAG_STRING -> "String";
            case Tag.TAG_COMPOUND -> "Compound";
            case Tag.TAG_LIST -> "List";
            case Tag.TAG_INT_ARRAY -> "Int[]";
            case Tag.TAG_LONG_ARRAY -> "Long[]";
            default -> "Byte[]";
        };
    }

    private void write(Row row,String s) {
        var spec=rule(row);
        spec.parse(s);
        if(s.equals(SpawnRules.initial(preview,base,row.key)))edits.remove(row.key);
        else {
            if(!edits.containsKey(row.key) && edits.size()>=SpawnRules.MAX_EDITS)throw new IllegalArgumentException("最多修改 48 个字段");
            edits.put(row.key,s);
        }
        message="已修改  "+row.label;
    }
    private void begin(Row row){
        if(branch(row.tag)){toggle(row);return;}
        var spec=rule(row);
        if(spec!=null && spec.toggle()){
            try {write(row,text(row).equals("0")?"1":"0");}
            catch(IllegalArgumentException e){message=e.getMessage();}
            return;
        }
        editing=row;
        String current=text(row);
        value=input("字段值",spec==null?Math.max(96,current.length()):SpawnRules.MAX_TEXT);
        value.setValue(current);
        value.setEditable(spec!=null);
        value.setTextColorUneditable(MUTED);
        value.setFocused(true);
        value.setHighlightPos(0);
        message="";
    }
    boolean click(){
        if(value!=null && ui.mx>=value.getX() && ui.mx<=value.getX()+value.getWidth()
                && ui.my>=value.getY()-4 && ui.my<value.getY()+12){
            int cursor=value.getCursorPosition();
            String content=value.getValue();
            String before=mc.font.plainSubstrByWidth(content.substring(0,cursor),value.getWidth()-4,true);
            int begin=cursor-before.length();
            value.moveCursorTo(begin+mc.font.plainSubstrByWidth(content.substring(begin),ui.mx-value.getX()).length());
            return false;
        }
        return beforeClick();
    }
    private boolean beforeClick(){
        search.setFocused(false);filter.setFocused(false);
        if(editing==null)return true;
        if(rule(editing)!=null){
            try {write(editing,value.getValue());}
            catch(IllegalArgumentException e){message=e.getMessage()+" · Esc 取消";return false;}
        }
        editing=null;value=null;return true;
    }
    private void arm(){
        if(preview==null || !problem.isEmpty())return;
        ToolClient.armed=new ToolClient.Blueprint(selected.id,selected.name,Map.copyOf(edits));
        mc.player.displayClientMessage(Component.literal("已选择 "+selected.name+" · 左键空地生成，右键更换"),true);
        ui.onClose();
    }
    private void box(EditBox b,int x,int y,int width,String hint,float tick) {
        ui.box(x,y,width,17,WHITE);
        b.setX(x+4);b.setY(y+5);b.setWidth(width-8);
        if(b.getValue().isEmpty() && !b.isFocused())ui.text(hint,x+5,y+5,MUTED,width-8);
        // Vanilla EditBox includes a dark shadow intended for a black background.
        String content=b.getValue();
        if(b.isFocused()){
            int cursor=b.getCursorPosition();
            String before=mc.font.plainSubstrByWidth(content.substring(0,cursor),width-12,true);
            int caret=x+4+mc.font.width(before);
            String highlight=b.getHighlighted();
            if(!highlight.isEmpty()){
                int len=Math.min(width-8,mc.font.width(highlight));
                int left=cursor==0?caret:Math.max(x+3,caret-len);
                ui.g.fill(left,y+2,Math.min(left+len,x+width-3),y+15,SKY);
            }
            ui.text(before,x+4,y+5,INK,width-8);
            ui.text(content.substring(cursor),caret+1,y+5,INK,x+width-caret-5);
            ui.g.fill(caret,y+3,caret+1,y+14,BLUE);
            ui.g.renderOutline(x,y,width,17,BLUE);
        } else if(!content.isEmpty())ui.text(content,x+4,y+5,INK,width-8);
        if(b!=value)ui.hit(x,y,width,17,()->{b.setFocused(true);b.moveCursorToEnd();});
    }

    void draw(float tick,int left,int right){
        side=left;edge=right;
        int x=side+5, width=edge-x-4;
        ui.g.fill(x-1,27,edge-3,ui.bottom+2,0xcdd3dce1);
        ui.box(edge,27,ui.w-edge-9,ui.bottom-25,WHITE);
        catalog(tick);
        ui.band("三维预览   /   "+(selected==null?"实体生成":selected.name),x,29,width);
        if(selected!=null) {
            ui.text(selected.id.toString(),x+6,52,MUTED,width-12);
            if(problem.isEmpty() && preview!=null)model(preview,tick,x,65,edge-5,ui.bottom-46);
            else ui.center(problem,x,ui.h/2,width,RED);
            ui.center(renderError.isEmpty()?"拖动旋转   滚轮缩放":renderError,x,ui.bottom-39,width,MUTED);
            ui.button("复位",x+5,ui.bottom-23,45,false,()->{zoom=1;yaw=34;pitch=14;});
            ui.text(selected.vehicle?"载具":switch(selected.type.getCategory()){
                case MONSTER -> "敌对生物";
                case CREATURE -> "生物";
                case WATER_CREATURE,WATER_AMBIENT,UNDERGROUND_WATER_CREATURE,AXOLOTLS -> "水生生物";
                case AMBIENT -> "环境生物";
                default -> "其他实体";
            },x+57,ui.bottom-18,MUTED,width-66);
        } else ui.center("正在识别注册实体…",x,ui.h/2,width,MUTED);
        fields(tick);
        int y=ui.h-27;
        String hint=message.isEmpty()?"左键空地生成一只 · 左键对车编辑 · 右键更换工具":message;
        ui.text(hint,13,y+5,INK,ui.w-287);
        if(ToolClient.armed!=null)ui.button("退出生成",ui.w-268,y,66,false,()->{ToolClient.armed=null;message="已退出生成模式";});
        ui.button("重置参数",ui.w-198,y,66,false,()->{if(selected!=null)choose(selected);});
        if(preview!=null && problem.isEmpty())ui.button("选定并返回游戏",ui.w-128,y,115,true,this::arm);
        else ui.center("不可生成",ui.w-128,y+4,115,RED);
    }

    private void catalog(float tick){
        String q=search.getValue().strip().toLowerCase(Locale.ROOT);
        var matches=catalog.stream().filter(e->q.isEmpty() || (e.name+" "+e.id+(e.vehicle?" 载具":"")).toLowerCase(Locale.ROOT).contains(q)).toList();
        ui.band("实体列表   "+matches.size()+(remaining.isEmpty()?"":"  加载中"),11,147,side-12);
        box(search,13,165,side-16,"搜索名称或注册 ID",tick);
        int visible=Math.max(1,(ui.bottom-202)/18);
        limit=Math.max(0,matches.size()-visible);
        start=Mth.clamp(start,0,limit);
        for(int i=start;i<Math.min(start+visible,matches.size());i++){
            Entry entry=matches.get(i);
            int y=185+(i-start)*18;
            boolean hover=ui.mx>=12 && ui.mx<side-2 && ui.my>=y && ui.my<y+18;
            ui.g.fill(12,y,side-3,y+17,entry==selected?GOLD:hover?SKY:i%2==0?0xffedf2f6:WHITE);
            ui.text(entry.vehicle?"车":!entry.reason.isEmpty()?"×":"·",16,y+5,entry.vehicle?BLUE:MUTED,10);
            ui.text(entry.name,29,y+5,entry.reason.isEmpty()?INK:MUTED,side-37);
            ui.hit(12,y,side-15,17,()->choose(entry));
            if(hover && entry!=selected)ui.text(entry.id.toString(),side+10,ui.bottom-59,INK,edge-side-22);
        }
        if(matches.isEmpty())ui.text("没有匹配实体",15,191,MUTED,side-19);
        ui.text("滚轮翻页  "+(matches.isEmpty()?0:start+1)+" / "+matches.size(),15,ui.bottom-13,MUTED,side-21);
    }

    private void fields(float tick) {
        int x=edge+5,w=ui.w-edge-19;
        ui.band((serverTemplate?"服务端模板":"本地模板")+"   /   已修改 "+edits.size()+" 项",x,29,w);
        if(preview==null || !problem.isEmpty()){
            ui.text(problem,x+4,57,RED,w-6);return;
        }
        ui.button("常用参数",x,47,w/2-1,!raw,()->{raw=false;offset=0;});
        ui.button("完整 NBT",x+w/2+1,47,w/2-1,raw,()->{raw=true;offset=0;});
        int y=68;
        List<Row> list=common;
        if(raw){
            box(filter,x,67,w,"搜索 NBT 路径",tick);
            y=88;
            String q=filter.getValue().toLowerCase(Locale.ROOT);
            list=q.isBlank()?tree:tree.stream().filter(r->r.path.toLowerCase(Locale.ROOT).contains(q)).toList();
        }
        int end=ui.bottom-55;
        int visible=Math.max(1,(end-y)/18);
        maxOffset=Math.max(0,list.size()-visible);offset=Mth.clamp(offset,0,maxOffset);
        String detail="";
        for(int i=offset;i<Math.min(list.size(),visible+offset);i++,y+=18){
            Row r=list.get(i);var spec=rule(r);
            boolean hover=ui.mx>=x && ui.mx<x+w && ui.my>=y && ui.my<y+17;
            int bg=editing==r?GOLD:hover?SKY:edits.containsKey(r.key)?0xffffefbd:i%2==0?0xffedf2f6:WHITE;
            ui.g.fill(x,y,x+w,y+17,bg);
            int indent=Math.min(34,r.depth*7);
            String label=(branch(r.tag)?collapsed.contains(r.path)?"+ ":"− ":"")+r.label;
            int split=x+w*3/5;
            ui.text(label,x+3+indent,y+5,INK,split-x-5-indent);
            String data=text(r);
            if(spec!=null && spec.toggle())data=data.equals("0")?"关":"开";
            ui.text(data.isEmpty()?"未设置":data,split+2,y+5,spec==null?MUTED:BLUE,w*2/5-5);
            ui.hit(x,y,w,17,()->begin(r));
            if(hover)detail=r.path;
        }
        ui.text((list.isEmpty()?0:offset+1)+" / "+list.size()+"   蓝色可编辑  ·  灰色只读",x+2,end+2,MUTED,w-3);
        if(editing!=null) {
            var r=rule(editing);
            ui.text(typeName(r==null?editing.tag.getId():r.type())+"  "+editing.path+(r==null?"  只读":""),x+2,end+16,INK,w-4);
            box(value,x,end+30,w-40,"输入值",tick);
            ui.button(r==null?"关闭":"确定",x+w-38,end+30,38,true,()->{});
        } else {
            ui.text(detail.isEmpty()?"点击数值修改，回车确认":detail,x+2,end+18,INK,w-4);
            ui.text(raw?"展开分组查看子项 · 保护身份和位置":"仅影响新生成的实体",x+2,end+34,MUTED,w-4);
        }
    }

    void model(Entity e,float tick,int x,int y,int x2,int y2) {
        side=x-5;edge=x2+5;top=y;bottom=y2;
        if(e==preview && !renderError.isEmpty())return;
        var g=ui.g;
        g.flush();ui.clip(x,y,x2,y2);
        PoseStack pose=new PoseStack();
        pose.last().pose().set(g.pose().last().pose());
        var bounds=e.getBoundingBox();
        float span=(float)Math.max(.45,Math.max(e.getBbWidth()*(e instanceof VehicleEntity?1.9:1.68),Math.max(bounds.getXsize(),bounds.getZsize())));
        if(e==preview)span=Math.max(span,vehicleSpan);
        float factor=Math.min((x2-x)*.82f/span,(y2-y)*.68f/Math.max(.5f,e.getBbHeight()))*zoom;
        pose.translate((x+x2)*.5,(y+y2)*.5,175);
        PreviewLighting.scale(pose,factor);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.YP.rotationDegrees(yaw+e.getYRot()));
        pose.translate(0,-e.getBbHeight()*.45,0);
        try {
            PreviewLighting.render(g,e,pose,tick,15728880);
        } catch(RuntimeException | LinkageError ex) {
            if(e==preview)renderError="此类型没有独立模型预览";
        } finally {g.disableScissor();}
    }

    void press(int x,int y){drag=x>side && x<edge && y>=top && y<=bottom;}
    void drag(double dx,double dy){if(drag){yaw+=dx;pitch=Mth.clamp(pitch+(float)dy,-80,80);}}
    void release(){drag=false;}
    void scroll(double x,double y,double delta) {
        int step=delta>0?-1:1;
        if(x<side)start=Mth.clamp(start+step*3,0,limit);
        else if(x>edge)offset=Mth.clamp(offset+step*3,0,maxOffset);
        else zoom=Mth.clamp(zoom*(delta>0?1.12f:.89f),.15f,6f);
    }
    private EditBox active(){return value!=null?value:search.isFocused()?search:filter.isFocused()?filter:null;}
    boolean type(char c,int mods){var b=active();return b!=null && b.charTyped(c,mods);}
    boolean key(int key,int scan,int mods){
        EditBox b=active();
        if(b==null)return false;
        if(key==GLFW.GLFW_KEY_ESCAPE){editing=null;value=null;b.setFocused(false);message="";return true;}
        if(key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER){beforeClick();return true;}
        b.keyPressed(key,scan,mods);return true;
    }
}

