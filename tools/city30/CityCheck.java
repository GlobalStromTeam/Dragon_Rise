package drtest;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.lang.reflect.*;

public class CityCheck {
  static Class<?> c(String name) { try { return Class.forName(name); } catch(Exception e) { throw new RuntimeException(e); } }
  static Object run(Object obj,String m,Class<?>[] sig,Object... args) {
    try {
      Class<?> type=obj instanceof String ? c((String)obj) : obj.getClass();
      if(m.equals("new")) return type.getConstructor(sig).newInstance(args);
      return type.getMethod(m,sig).invoke(obj instanceof String ? null : obj,args);
    } catch(Exception e) { throw new RuntimeException(e); }
  }
  static Class<?>[] sig(Class<?>... p){ return p; }
  static Object pos(int x,int y,int z) {return run("gu","new",sig(int.class,int.class,int.class),x,y,z);}
  static List<?> list(Object o,String n,int id){return (List<?>)run(o,"c",sig(String.class,int.class),n,id);}
  static String name(Object s){return (String)run(s,"l",sig(String.class),"Name");}
  static Object block(Object h,Object xyz) {return run("rd","a",sig(c("dcb")),run(h,"a",sig(c("gu")),xyz));}
  static int num(Object o, String m) {return (int)run(o,m,sig());}
  static String text="";
  static void test(Object h){
    try{
      Object world=run(h,"a",sig()), server=run(world,"n",sig());
      Object cmds=run(server,"aC",sig()), src=run(server,"aD",sig());
      Object listener=Proxy.newProxyInstance(c("dr").getClassLoader(),new Class<?>[]{c("dr")},(o,m,v)->{
        if(m.getName().equals("a")){
          text=(String)c("sw").getMethod("getString").invoke(v[0]);System.out.println("CHAT "+text);
          return null;
        }
        if (m.getReturnType()==boolean.class)return !m.getName().equals("N_");
        if (m.getName().equals("toString"))return "CityCheck";
        return null;
      });
      Object source=run(src,"a",sig(c("dr")),listener);
      for(String id:new String[]{"#drcity:towns","drcity:oasis","drcity:elms","drcity:market"}){
        text="";
        long start=System.currentTimeMillis();
        var found=run(cmds,"a",sig(c("ds"),String.class),source,"locate structure "+id);
        System.out.println("LOCATED "+id+" "+found+" ms="+(System.currentTimeMillis()-start));
        if(id.startsWith("#"))continue;
        var matcher=java.util.regex.Pattern.compile("\\[(-?[0-9]+), [^,]+, (-?[0-9]+)\\]").matcher(text);
        if(!matcher.find()){System.out.println("MISSING "+id);continue;}
        int X=Integer.parseInt(matcher.group(1)), Z=Integer.parseInt(matcher.group(2));
        Object chunk=run(world,"d",sig(int.class,int.class),X>>4,Z>>4);
        Map<?,?> starts=(Map<?,?>)run(chunk,"g",sig());
        for(Object str:starts.values()){
          if(!(boolean)run(str,"b",sig()))continue;
          for(Object piece:(List<?>)run(str,"i",sig())){
            Object bbox=run(piece,"f",sig());
            int x1=num(bbox,"g"),y=num(bbox,"h"),z1=num(bbox,"i"),x2=num(bbox,"j"),z2=num(bbox,"l");
            if((x2-x1+1)*(z2-z1+1)!=96*80)continue;
            System.out.println("NATURAL "+id+" "+bbox+" "+run(piece,"a",sig()));
            int n=0;Map<String,Integer> blocks=new TreeMap<>();
            for(int x:new int[]{x1+1,(x1+x2)/2,x2-1})for(int z:new int[]{z1+1,(z1+z2)/2,z2-1}){
              run(world,"d",sig(int.class,int.class),x>>4,z>>4);
              String b=name(run("rd","a",sig(c("dcb")),run(world,"a_",sig(c("gu")),pos(x,y+5,z))));
              blocks.merge(b,1,Integer::sum); if(b.equals("minecraft:smooth_stone"))n++;
            }
            System.out.println("FOUNDATION "+id+" checked="+n+"/9 "+blocks);
          }
        }
      }
      System.out.println("FIND "+run(cmds,"a",sig(c("ds"),String.class),source,"function drcity:find"));
      System.out.println("NATIVE_DONE");
    } catch(Exception ex){ex.printStackTrace();}
    run(h,"g",sig());
  }
  static Object enable(Object srv){
    try{
      var wd=run(srv,"aU",sig());var opt=c("dzc").getDeclaredField("g");opt.setAccessible(true);
      opt.set(wd,run("dii","new",sig(long.class,boolean.class,boolean.class),0L,true,false));
      // Only in the temporary test server: use the normal overworld in place of the flat GameTest preset.
      Object access=run(srv,"aV",sig());
      Object dimensions=c("hs").getMethod("d",c("acp")).invoke(access,c("jc").getField("aI").get(null));
      Object holder=c("hr").getMethod("f",c("acp")).invoke(dimensions,c("dfl").getField("b").get(null));
      Object normal=run("drq","b",sig(c("hs")),access);
      var bind=c("he$c").getDeclaredMethod("b",Object.class);bind.setAccessible(true);bind.invoke(holder,normal);
      System.out.println("OVERWORLD "+normal);
      return srv;
    }catch(Exception e){throw new RuntimeException(e);}
  }
  public static void main(String[] args)throws Exception{
    run("aa","a",sig()); run("acs","a",sig()); c("aa").getField("aS").setBoolean(null,true);
    Path base=Files.createTempDirectory(Path.of("../city30"),"world-");
    var access=run(run("dyy","b",sig(Path.class),base),"d",sig(String.class),"test");
    var folder=Files.createDirectories(base.resolve("test/datapacks"));
    Files.copy(Path.of("../../art/city30/Three_Cities_1.20.1.zip"),folder.resolve("drcity.zip"));
    Path probe=Files.createDirectories(folder.resolve("test_world"));
    Files.writeString(probe.resolve("pack.mcmeta"),"{\"pack\":{\"pack_format\":15,\"description\":\"test normal terrain\"}}");
    Files.createDirectories(probe.resolve("data/test/structures"));
    Files.copy(Path.of("../../art/town_atlas/nbt/m03_straight.nbt"),probe.resolve("data/test/structures/probe.nbt"));
    var packs=run("akl","a",sig(c("dyy$c")),access);
    Consumer<Object> callback=h->run(h,"b",sig(long.class,Runnable.class),5L,(Runnable)()->test(h));
    var probeCase=run("qi","new",sig(String.class,String.class,String.class,int.class,long.class,boolean.class,Consumer.class),"town","city.check","test:probe",10000,0L,true,callback);
    var batches=List.of(run("pm","new",sig(String.class,Collection.class,Consumer.class,Consumer.class),"city",List.of(probeCase),null,null));
    Function<Thread,Object> setup=t->enable(run("pw","a",sig(Thread.class,c("dyy$c"),c("aki"),Collection.class,c("gu")),t,access,packs,batches,pos(0,175,0)));
    run("net.minecraft.server.MinecraftServer","a",sig(Function.class),setup);
  }
}
