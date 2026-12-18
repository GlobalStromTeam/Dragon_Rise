import * as T from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
import {TransformControls} from 'three/addons/controls/TransformControls.js';
import {inflateSync,unzipSync} from 'fflate';
import {modify,applyEdits} from 'jsonc-parser';
const $=id=>document.getElementById(id), stage=$('stage'), vec=(v=[0,0,0])=>new T.Vector3(...v),
 rad=Math.PI/180,round=x=>+x.toFixed(7),arr=v=>v.toArray().map(round),clone=structuredClone;
const msg=(s,w=false)=>{$('status').textContent=s;$('status').className=w?'warn':''};
function guard(fn){return async(...a)=>{try{await fn(...a)}catch(e){if(e.name!=='AbortError'){console.error(e);msg(e.message,true);alert(e.message)}}}}
const scene=new T.Scene(),camera=new T.OrthographicCamera(-6,6,5,-5,.01,1500);
const gl=new T.WebGLRenderer({antialias:true,alpha:false});
gl.setPixelRatio(Math.min(devicePixelRatio,2));gl.setClearColor(0x101923);stage.prepend(gl.domElement);
const orbit=new OrbitControls(camera,gl.domElement),gizmo=new TransformControls(camera,gl.domElement);
const floor=new T.GridHelper(64,64,0x52647a,0x253444),boxes=new T.Group(),model=new T.Group();
scene.add(floor,boxes,model,gizmo.getHelper(),new T.HemisphereLight(0xffffff,0xbad6ff,1.85));
const sun=new T.DirectionalLight(0xfff5d9,2);sun.position.set(5,9,4);scene.add(sun);
gizmo.setSize(.78);
let pending=false;
function draw(){if(!pending){pending=true;requestAnimationFrame(()=>{pending=false;gl.render(scene,camera)})}}
orbit.addEventListener('change',draw);gizmo.addEventListener('change',draw);
function resize(){const w=stage.clientWidth,h=stage.clientHeight;if(!w||!h)return;gl.setSize(w,h,false);
 camera.left=-5*w/h;camera.right=-camera.left;camera.updateProjectionMatrix();draw()}
new ResizeObserver(resize).observe(stage);resize();
let data={},original={},text='',active,source,project,history=[],future=[],index=0,records=[],frames=new Map(),meta={},geo,view='iso',mode='translate',pointer,dragging=false,loading=false,issues=[];
const sources=[],builtin={name:'内置项目快照',files:new Map(),entries:[]};
const ns='dragonrise_reforge',key=p=>p.replaceAll('\\','/').replace(/^\.\//,'');
for(const p of Object.keys(pack.files))builtin.files.set(p,()=>inflateSync(Uint8Array.from(atob(pack.files[p]),s=>s.charCodeAt(0))));
function register(s,p,read,handle){
 p=key(p);s.files.set(p,read);
 const m=p.match(/^data\/([^/]+)\/sbw\/vehicles\/(.+)\.json$/i);
 if(m)s.entries.push({ns:m[1],id:m[2],p,handle,read});
}
for(const [p,r] of builtin.files)register(builtin,p,r);
function option(el,v,t){el.add(new Option(t,String(v)))}
function addSource(s){
 if(!s.entries.length)throw Error('未找到 data/<命名空间>/sbw/vehicles 下的 JSON');
 s.entries.sort((a,b)=>a.id.localeCompare(b.id));option($('source'),sources.length,s.name);sources.push(s)
}
async function sub(h,path){try{for(const n of path.split('/').filter(Boolean))h=await h.getDirectoryHandle(n);return h}catch{return null}}
async function folder(h,isProject){
 const s={name:(isProject?'项目 · ':'数据包 · ')+h.name,files:new Map(),entries:[]};
 const root=await sub(h,'src/main/resources')||h;
 async function walk(dir,p,deep=true){
  if(!dir)return;
  for await(const [name,file] of dir.entries()){
   if(file.kind==='directory'){if(deep)await walk(file,p+name+'/');continue}
   if(/\.(json|png)$/i.test(name))register(s,p+name,async()=>new Uint8Array(await (await file.getFile()).arrayBuffer()),file)
  }
 }
 const dat=root.name==='data'?root:await sub(root,'data');
 if(dat){for await(const [n,dir] of dat.entries())if(dir.kind==='directory')await walk(await sub(dir,'sbw/vehicles'),'data/'+n+'/sbw/vehicles/')}
 else{
  const at=await sub(root,'sbw/vehicles')||await sub(root,'vehicles')||(root.name==='vehicles'?root:null);
  await walk(at,'data/'+(root.name==='vehicles'||root.name==='sbw'?ns:root.name)+'/sbw/vehicles/')
 }
 const assets=await sub(root,'assets');
 if(assets)for await(const [n,dir] of assets.entries())if(dir.kind==='directory')
  for(const p of ['sbw/vehicles','models/bedrock','textures/entity','geo'])await walk(await sub(dir,p),'assets/'+n+'/'+p+'/');
 return s
}
async function single(file,handle){
 const s={name:file.name,files:new Map(),entries:[]};
 if(file.name.toLowerCase().endsWith('.zip')){
  let total=0;
  const content=unzipSync(new Uint8Array(await file.arrayBuffer()),{filter:e=>{
   if(!/(^|\/)(data\/[^/]+\/sbw\/vehicles|assets\/[^/]+\/(sbw\/vehicles|models\/bedrock|textures\/entity|geo))\/.*\.(json|png)$/i.test(e.name))return false;
   total+=e.originalSize;if(total>350e6||e.originalSize>35e6)throw Error('压缩包过大，请解压后打开目录');return true}});
  for(const [p,bytes] of Object.entries(content))register(s,p.replace(/^.*?\/(?=(data|assets)\/)/,''),()=>bytes)
 }else{
  const bytes=new Uint8Array(await file.arrayBuffer());const obj=parse(bytes);
  if(!obj.OBB&&!obj.AmmoRack&&!obj.AmmoRacks&&!obj.EngineType&&!obj.Weapons&&!obj.Seats)throw Error('请选择载具数据 JSON，而非模型文件');
  const [n,id]=obj.ID?.includes(':')?obj.ID.split(':'):[ns,file.name.slice(0,-5)];
  register(s,'data/'+n+'/sbw/vehicles/'+id+'.json',handle?async()=>new Uint8Array(await (await handle.getFile()).arrayBuffer()):()=>bytes,handle)
 }
 return s
}
const decode=b=>new TextDecoder('utf-8',{ignoreBOM:true}).decode(b),parse=b=>JSON.parse(decode(b).replace(/^\uFEFF/,''));
function filter(){const q=$('search').value.toLowerCase(),el=$('vehicles');el.replaceChildren();
 source.entries.forEach((e,i)=>{if(e.id.toLowerCase().includes(q))option(el,i,e.ns===ns?e.id:e.ns+':'+e.id)});
 if(source.entries.includes(active)&&active.id.toLowerCase().includes(q))el.value=source.entries.indexOf(active);
 else {el.insertBefore(new Option(el.length?'选择匹配载具…':'没有匹配载具',''),el.firstChild);el.firstChild.disabled=true;el.value=''}}
function resource(path){for(const s of [source,project,builtin])if(s?.files.has(path))return s.files.get(path)()}
const asset=(u,n)=>'assets/'+(u.includes(':')?u.replace(':','/'):n+'/'+u);
function changed(){return JSON.stringify(data)!==JSON.stringify(original)}
function allow(){return !loading&&(!changed()||confirm('放弃当前未保存的编辑？'))}
const bed=v=>vec(v).multiply(vec([1,1,-1])).divideScalar(16);
function transform(b){
 const p=bed(b.pivot),[x,y,z]=b.rotation||[0,0,0];
 return new T.Matrix4().makeRotationFromEuler(new T.Euler(x*rad,-y*rad,-z*rad,'ZYX')).setPosition(p)
 .multiply(new T.Matrix4().makeTranslation(-p.x,-p.y,-p.z))
}
const corners={north:[2,6,0],south:[7,3,5],west:[6,7,4],east:[3,2,1],up:[3,7,2],down:[0,4,1]};
function uvMap(c,b){
 if(!Array.isArray(c.uv))return c.uv||{};
 const [u,v]=c.uv,[x,y,z]=c.size.map(Math.floor),r={north:[u+z,v+z,x,y],south:[u+2*z+x,v+z,x,y],
 up:[u+z,v,x,z],down:[u+z+x,v+z,x,-z],east:[u,v+z,z,y],west:[u+z+x,v+z,z,y]};
 if(c.mirror??b.mirror){[r.west,r.east]=[r.east,r.west];for(const d of Object.values(r)){d[0]+=d[2];d[2]*=-1}}
 return Object.fromEntries(Object.entries(r).map(([k,a])=>[k,{uv:a.slice(0,2),uv_size:a.slice(2)}]))
}
function clear(group){
 for(const m of group.children){m.geometry.dispose();m.material.map?.dispose();m.material.dispose()}
 group.clear()
}
function geometry(g,map){
 const bones=new Map(g.bones.map(b=>[b.name,b])),pos=[],uv=[],w=g.description.texture_width,h=g.description.texture_height;
 function frame(b,depth=0){
  if(depth>128)throw Error('骨骼层级异常');
  if(frames.has(b.name))return frames.get(b.name);
  const parent=bones.has(b.parent)?frame(bones.get(b.parent),depth+1):null;
  const m=transform(b);if(parent)m.premultiply(parent.m);
  const f={m,p:bed(b.pivot).applyMatrix4(m),q:new T.Quaternion().setFromRotationMatrix(m),cubes:[],
    hide:parent?.hide||/^(obb|camo_|flare|shell|trackMov|trackRot)/i.test(b.name)};
  frames.set(b.name,f);return f
 }
 function vertex(p,u,v){pos.push(p.x,p.y,p.z);uv.push(u,v)}
 for(const b of bones.values()){
  const f=frame(b);
  for(const c of b.cubes||[]){
   const m=transform(c).premultiply(f.m),o=bed(c.origin),s=bed(c.size),d=(c.inflate??b.inflate??0)/16;
   const p=o.clone().addScaledVector(s,.5).applyMatrix4(m),q=new T.Quaternion().setFromRotationMatrix(m);
   f.cubes.push({p,q,s:vec(c.size.map(a=>Math.abs(a)/16+2*d))});
   if(f.hide)continue;
   const points=Array.from({length:8},(_,i)=>o.clone().add(vec([i>>2,(i>>1)&1,i&1]).multiply(s))
    .add(vec([i&4?d:-d,i&2?d:-d,i&1?-d:d])).applyMatrix4(m));
   for(const [side,d] of Object.entries(uvMap(c,b))){
    if(!corners[side]||!d?.uv_size)continue;
    let [a,b1,c1]=corners[side].map(i=>points[i]);
    const fourth=()=>b1.clone().add(c1).sub(a);
    for(let i=0;i<((d.uv_rotation||0)+360)%360;i+=90)[a,b1,c1]=[b1,fourth(),a];
    const [x,y]=d.uv,[dx,dy]=d.uv_size;
    const pts=[a,b1,c1,fourth()];
    for(const j of [0,1,2,2,1,3])vertex(pts[j],(x+(j&1)*dx)/w,(y+(j>>1)*dy)/h)
   }
  }
  const mesh=b.poly_mesh;
  if(mesh&&!f.hide&&Array.isArray(mesh.polys))for(const poly of mesh.polys){
   for(let i=2;i<poly.length;i++)for(const [j,,k] of [poly[0],poly[i-1],poly[i]]){
    const [u,v]=mesh.uvs[k];vertex(bed(mesh.positions[j]).applyMatrix4(f.m),mesh.normalized_uvs?u:u/w,mesh.normalized_uvs?1-v:1-v/h)
   }
  }
 }
 if(!pos.length)return;
 const buf=new T.BufferGeometry();
 buf.setAttribute('position',new T.Float32BufferAttribute(pos,3));buf.setAttribute('uv',new T.Float32BufferAttribute(uv,2));buf.computeVertexNormals();
 model.add(new T.Mesh(buf,new T.MeshLambertMaterial({map,color:map?0xffffff:0x88969e,side:T.DoubleSide,alphaTest:.03,transparent:true})))
}
function belts(tracked){
 for(const side of ['Left','Right']){
  const wheels=tracked?.[side]?.Wheels?.filter(a=>a.Radius&&frames.has(a.Bone))||[];
  if(wheels.length<3)continue;
  const edge=[],width=Math.max(...wheels.map(a=>a.HalfWidth||.14))*1.25;
  for(let i=0;i<=96;i++){
   const y=Math.cos(i*Math.PI/48),z=Math.sin(i*Math.PI/48);
   let best=-Infinity,v;
   for(const a of wheels){
    const p=frames.get(a.Bone).p,t=p.y*y+p.z*z+a.Radius;
    if(t>best){best=t;v=p.clone().addScaledVector(vec([0,y,z]),a.Radius+.027)}
   }
   edge.push(v)
  }
  const pts=[];
  for(let i=1;i<edge.length;i++)for(const j of [0,1,2,2,1,3]){
   const p=edge[i-1+(j>>1)];pts.push(p.x+(j&1?width:-width),p.y,p.z)
  }
  const buf=new T.BufferGeometry();buf.setAttribute('position',new T.Float32BufferAttribute(pts,3));buf.computeVertexNormals();
  model.add(new T.Mesh(buf,new T.MeshLambertMaterial({color:0x414751,side:T.DoubleSide,transparent:true})))
 }
}
function opacity(){for(const m of model.children){m.material.opacity=$('alpha').value/100;m.visible=m.material.opacity>0}draw()}
async function preview(){
 clear(model);frames.clear();issues=[];
 const {id,ns:n}=active;
 for(const domain of new Set([n,ns])){
  const prefix='assets/'+domain+'/',cfg=await resource(prefix+'sbw/vehicles/'+id+'.json');
  meta=cfg?parse(cfg):{};
  const m=meta.Models?.[0]||meta.Model||{};
  const bytes=await resource(typeof m.Model==='string'?asset(m.Model,domain):prefix+'models/bedrock/vehicle/'+id+'.geo.json');
  if(!bytes)continue;
  geo=parse(bytes)['minecraft:geometry'][0];
  const tex=await resource(typeof m.Texture==='string'?asset(m.Texture,domain):prefix+'textures/entity/'+id+'.png');
  let map=null;
  if(tex){
   const url=URL.createObjectURL(new Blob([tex],{type:'image/png'}));
   try{map=await new T.TextureLoader().loadAsync(url);map.flipY=false;map.colorSpace=T.SRGBColorSpace;map.magFilter=map.minFilter=T.NearestFilter}
   catch{issues.push('贴图解码失败')}finally{URL.revokeObjectURL(url)}
  }else issues.push('缺少贴图');
  geometry(geo,map);
  const fallback=project?.files.get(pack.db[id])||builtin.files.get(pack.db[id]);
  belts(data.Physics?.Tracked||(fallback&&parse(await fallback()).Physics?.Tracked));opacity();return
 }
 issues.push('未找到同名模型，仅显示数据框')
}
const zero={p:vec(),q:new T.Quaternion()};
function base(name='Vehicle'){
 const [kind,id]=name.split(':');
 if(['Vehicle','Default',''].includes(kind))return zero;
 const turret=data.Turrets?.find(t=>t.Id===(id||'main'))||data.Turrets?.[0];
 const barrel=kind==='Barrel';
 if(['Barrel','Turret'].includes(kind)){
  if(!turret&&Array.isArray(data.TurretPos))return {p:vec(data.TurretPos).add(vec(barrel?data.BarrelPos:undefined)),q:zero.q};
  const f=frames.get(barrel?turret?.PitchBone||'barrel':turret?.YawBone||'turret');
  if(f)return f
 }
 issues.push('未识别变换 '+name+'，按车体预览');return zero
}
function pose(b){
 const t=base(b.Transform),r=base(b.Rotation);
 return {p:vec(b.Position).applyQuaternion(t.q).add(t.p),s:vec(b.Size).multiplyScalar(2),
 q:new T.Quaternion().setFromEuler(new T.Euler(...(b.CustomRotate||[0,0,0]).map(x=>x*rad),'YXZ')).premultiply(r.q)}
}
function local(b,p,q){
 if(p){const t=base(b.Transform);b.Position=arr(p.clone().sub(t.p).applyQuaternion(t.q.clone().invert()))}
 if(q){const e=new T.Euler().setFromQuaternion(base(b.Rotation).q.clone().invert().multiply(q),'YXZ');b.CustomRotate=[e.x,e.y,e.z].map(x=>round(x/rad))}
}
const colors={Body:0x6fb9ea,Empty:0x929cad,MainEngine:0xf97484,SubEngine:0xe05e99,Turret:0xc192ff,Collision:0xffda69,
 WheelLeft:0x59ddb8,WheelRight:0x42d6dc,Interactive:0xf19bd8,AmmoRack:0xff8e32};
function entries(){
 return ['OBB','AmmoRack','AmmoRacks'].flatMap(k=>{
  const a=data[k];return (!a?[]:Array.isArray(a)?a:[a]).map((b,i)=>({k,i,b,rack:k!=='OBB',part:k==='OBB'?b.Part||'Body':'AmmoRack'}))
 })
}
function title(r){return r.rack?'弹药架':r.part}
function status(){
 const dirty=changed();
 $('dirty').textContent=(dirty?'● 未保存　':'')+(active?.handle?'可写回':'只读源 · 可导出');
 $('save').disabled=!active?.handle||!dirty||loading;
 $('undo').disabled=!history.length;$('redo').disabled=!future.length;
 const unique=[...new Set(issues)];msg(unique.join(' · ')||'静态预览　｜　尺寸为半长，1 格 = 16 模型单位',!!unique.length)
}
function snapshot(){return {data:clone(data),index}}
function remember(){history.push(snapshot());if(history.length>100)history.shift();future=[]}
function undo(from,to){
 if(!from.length||dragging||loading)return;
 to.push(snapshot());({data,index}=from.pop());refresh()
}
function updateCenter(b,v){
 const t=data.Physics?.Tracked;
 if(b.Part==='Collision'&&t?.ChassisOrigin&&JSON.stringify(t.ChassisOrigin)===JSON.stringify(b.Position))t.ChassisOrigin=v.slice();
 b.Position=v
}
function pick(i){index=i;refresh();$('list').children[i]?.scrollIntoView({block:'nearest'})}
function rebuild(){
 gizmo.detach();clear(boxes);records=entries();index=Math.max(0,Math.min(records.length-1,index));
 const list=$('list');list.replaceChildren();
 records.forEach((r,i)=>{
  const {b}=r,sel=i===index,color=colors[r.part]||colors.Body;
  const btn=document.createElement('button'),dot=document.createElement('i'),num=document.createElement('span');
  dot.style.background='#'+color.toString(16).padStart(6,'0');num.textContent=String(i+1).padStart(2,'0');
  btn.append(dot,num,b.Bone||title(r));btn.onclick=()=>pick(i);btn.classList.toggle('on',sel);list.append(btn);
  if(b.Bone){const tag=document.createElement('small');tag.textContent='骨骼';btn.append(tag)}
  r.shapes=b.Bone?frames.get(b.Bone)?.cubes||[]:[pose(b)];
  if(!r.shapes.length)issues.push('无可用骨骼框：'+b.Bone);
  if(!sel&&$('solo').checked)return;
  for(const {p,q,s} of r.shapes){
   const mesh=new T.Mesh(new T.BoxGeometry(),new T.MeshBasicMaterial({color,depthTest:false,depthWrite:false,transparent:true,opacity:sel?.24:.035}));
   mesh.position.copy(p);mesh.quaternion.copy(q);mesh.scale.copy(s).max(vec([.009,.009,.009]));
   if(!s.lengthSq())mesh.scale.setScalar(.075);
   const edge=new T.LineSegments(new T.EdgesGeometry(mesh.geometry),new T.LineBasicMaterial({color:sel&&!r.rack?0xffffff:color,transparent:true,opacity:sel?1:.62,depthTest:false,depthWrite:false}));
   edge.position.copy(p);edge.quaternion.copy(q);edge.scale.copy(mesh.scale);
   mesh.userData={i,edge};mesh.renderOrder=sel?3:1;edge.renderOrder=sel?4:2;boxes.add(mesh,edge);
   if(sel&&!b.Bone&&!(mode==='scale'&&s.toArray().some(x=>x<=0)))gizmo.attach(mesh)
  }
 });
 $('count').textContent='框 · '+records.length;
 $('tip').textContent=records[index]?.b.Bone?'骨骼绑定 · 几何只读':mode==='scale'&&!gizmo.object?'请先输入非零半尺寸':'';
 draw()
}
const fields=$('fields');
function el(type,txt,parent=fields){const e=document.createElement(type);if(txt!=null)e.textContent=txt;parent.append(e);return e}
function select(label,v,options,fn){
 el('label',label);const s=el('select');for(const val of new Set([...options,v]))option(s,val,val||'默认');
 s.value=v;s.onchange=()=>{remember();fn(s.value);refresh()}
}
function number(parent,v,step,min,fn){
 const e=el('input',null,parent);e.type='number';e.step=step;e.value=v;if(min!=null)e.min=min;
 e.onchange=()=>{const x=e.valueAsNumber;if(!Number.isFinite(x)||(min!=null&&x<min)){e.value=v;return}
 if(x!==v){remember();fn(x);refresh()}}
}
function panel(){
 fields.replaceChildren();const r=records[index];
 $('copy').disabled=$('remove').disabled=!r;$('name').textContent=r?title(r)+'  /  '+(index+1):'未选择碰撞框';
 if(!r)return;
 const {b}=r,ids=(data.Turrets||[]).map(t=>t.Id).filter(Boolean);
 if(!r.rack){
  select('部件 · Part',r.part,Object.keys(colors).filter(k=>k!=='AmmoRack'),x=>b.Part=x);
  if(b.Turret||r.part==='Turret')select('炮塔 ID',b.Turret||'',['','main',...ids],x=>{if(x)b.Turret=x;else delete b.Turret})
 }
 if(b.Bone){
  select('绑定骨骼',b.Bone,[...frames.keys()].filter(k=>frames.get(k).cubes.length).sort(),x=>b.Bone=x);
  el('p',r.shapes.length+' 个模型方块。编辑数值需先解除骨骼绑定。');
  const btn=el('button','转数值框');btn.disabled=!r.shapes.length;
  btn.onclick=()=>{
   if(!confirm('将按静态姿态展开，失去原骨骼动画绑定，是否继续？'))return;
   remember();const k=/barrel/i.test(b.Bone)?'Barrel':/turret/i.test(b.Bone)?'Turret':'Vehicle';
   data.OBB.splice(r.i,1,...r.shapes.map(({p,q,s})=>{
    const n={...b,Size:arr(s.clone().multiplyScalar(.5)),Transform:k,Rotation:k};delete n.Bone;local(n,p,q);return n
   }));refresh()
  };return
 }
 for(const [k,l] of [['Position','中心 · Position'],['Size','半尺寸 · Size'],['CustomRotate','旋转角 · CustomRotate']]){
  el('label',l);const row=el('div');row.className='vec';const a=b[k]||[0,0,0];
  a.forEach((v,i)=>number(el('label','XYZ'[i],row),v,k==='CustomRotate'?1:.01,k==='Size'?0:null,x=>{
   const n=a.slice();n[i]=x;if(k==='Position')updateCenter(b,n);else b[k]=n
  }));
  if(k==='Size')el('small','全尺寸　'+a.map(v=>+((2*v).toFixed(4))).join(' × '))
 }
 const bases=['Vehicle','Default','Turret','Barrel',...ids.flatMap(id=>['Turret:'+id,'Barrel:'+id])];
 for(const k of ['Transform','Rotation'])select(k==='Transform'?'定位 · Transform':'方向 · Rotation',b[k]||'Vehicle',bases,x=>b[k]=x);
 if(r.rack){
  el('label','弹药架生命值 · Health');number(fields,b.Health??data.PartHealth?.AmmoRack??250,1,1,x=>{b.Health=x;(data.PartHealth??={}).AmmoRack=x})
 }
}
let previewIssues=[];
function refresh(){issues=previewIssues.slice();rebuild();panel();status()}
function add(rack,copy=false){
 remember();const r=records[index],k=copy?r.k:rack?(data.AmmoRacks&&!data.AmmoRack?'AmmoRacks':'AmmoRack'):'OBB';
 const b=copy?clone(r.b):{Position:[0,1,0],Size:[.4,.3,.4],Transform:'Vehicle',Rotation:'Vehicle'};
 if(!copy&&rack){data.PartHealth??={};b.Health=data.PartHealth.AmmoRack??=250}
 if(!data[k])data[k]=[];if(!Array.isArray(data[k]))data[k]=[data[k]];
 data[k].push(b);pick(entries().findIndex(a=>a.b===b))
}
$('remove').onclick=()=>{const r=records[index];if(!r)return;remember();
 if(Array.isArray(data[r.k]))data[r.k].splice(r.i,1);else delete data[r.k];refresh()};
$('add').onclick=()=>add(false);$('rack').onclick=()=>add(true);$('copy').onclick=()=>add(false,true);
$('undo').onclick=()=>undo(history,future);$('redo').onclick=()=>undo(future,history);
$('grid').onchange=()=>{floor.visible=$('grid').checked;draw()};$('alpha').oninput=opacity;$('solo').onchange=refresh;
function fit(one=false){
 const bounds=new T.Box3();
 if(!one)bounds.setFromObject(model);
 for(const m of boxes.children)if(m.isMesh&&(!one||m.userData.i===index))bounds.expandByObject(m);
 if(bounds.isEmpty())bounds.setFromCenterAndSize(vec(),vec([5,5,5]));
 const center=bounds.getCenter(vec());orbit.target.copy(center);
 camera.up.set(0,view==='top'?0:1,view==='top'?-1:0);
 camera.position.copy(center).addScaledVector(vec(({iso:[6,4,9],side:[1,0,0],front:[0,0,1],top:[0,1,0],rear:[0,0,-1]})[view]).normalize(),100);
 camera.lookAt(center);camera.updateMatrixWorld();
 const projected=bounds.clone().applyMatrix4(camera.matrixWorldInverse),s=projected.getSize(vec());
 camera.zoom=.76*Math.min(2*camera.right/Math.max(.2,s.x),10/Math.max(.2,s.y));camera.updateProjectionMatrix();
 orbit.update();draw()
}
for(const btn of document.querySelectorAll('[data-view]'))btn.onclick=()=>{
 view=btn.dataset.view;for(const e of document.querySelectorAll('[data-view]'))e.classList.toggle('on',e===btn);fit()
};
$('fit').onclick=()=>fit();$('focus').onclick=()=>fit(true);
function switchMode(k){
 mode=k;gizmo.setMode(k);gizmo.setSpace(k==='translate'?'world':'local');
 for(const e of document.querySelectorAll('[data-mode]'))e.classList.toggle('on',e.dataset.mode===k);
 refresh()
}
for(const e of document.querySelectorAll('[data-mode]'))e.onclick=()=>switchMode(e.dataset.mode);
$('snap').onchange=()=>{const on=$('snap').checked;gizmo.setTranslationSnap(on?1/16:null);gizmo.setScaleSnap(on?1/16:null);gizmo.setRotationSnap(on?5*rad:null)};
gizmo.addEventListener('dragging-changed',e=>{orbit.enabled=!e.value});
gizmo.addEventListener('mouseDown',()=>{dragging=true;pointer=null;remember()});
gizmo.addEventListener('objectChange',()=>{
 const m=gizmo.object;if(!m||!dragging)return;
 const b=records[index].b;
 if(mode==='translate'){const n={...b};local(n,m.position);updateCenter(b,n.Position)}
 if(mode==='rotate')local(b,null,m.quaternion);
 if(mode==='scale'){m.scale.max(vec([.001,.001,.001]));b.Size=arr(m.scale.clone().multiplyScalar(.5))}
 const edge=m.userData.edge;edge.position.copy(m.position);edge.quaternion.copy(m.quaternion);edge.scale.copy(m.scale);
 panel();draw()
});
gizmo.addEventListener('mouseUp',()=>{dragging=false;refresh()});
const canvas=gl.domElement;
canvas.addEventListener('pointerdown',e=>{pointer=!dragging&&e.button===0?[e.clientX,e.clientY]:null});
canvas.addEventListener('pointerup',e=>{
 if(!pointer||dragging||Math.hypot(e.clientX-pointer[0],e.clientY-pointer[1])>4)return;
 const r=canvas.getBoundingClientRect(),ray=new T.Raycaster();
 ray.setFromCamera(new T.Vector2((e.clientX-r.x)/r.width*2-1,1-(e.clientY-r.y)/r.height*2),camera);
 const hits=[...new Set(ray.intersectObjects(boxes.children.filter(m=>m.isMesh)).map(h=>h.object.userData.i))];
 if(hits.length)pick(hits[(hits.indexOf(index)+1)%hits.length])
});
function validate(obj){
 if(obj.OBB!=null&&!Array.isArray(obj.OBB))throw Error('不支持此 OBB 格式');
 for(const k of ['OBB','AmmoRack','AmmoRacks'])for(const b of [].concat(obj[k]||[])){
  if(!b||typeof b!=='object')throw Error(k+' 不是有效碰撞框');
  for(const key of ['Size','Position','CustomRotate'])if(b[key]!=null&&(!Array.isArray(b[key])||b[key].length!==3||!b[key].every(Number.isFinite)))throw Error(k+' 的 '+key+' 不是三维数值');
  for(const key of ['Bone','Transform','Rotation'])if(b[key]!=null&&typeof b[key]!=='string')throw Error('不支持的 '+key);
 }
}
function syncSource(){
 $('source').value=sources.indexOf(source);filter();
 if(active)$('vehicles').value=source.entries.indexOf(active)
}
async function open(s,a,force=false){
 if(!a||(!force&&!allow())){syncSource();return}
 loading=true;document.querySelector('main').inert=true;msg('载入中…');
 try{
  const bytes=await a.read(),obj=parse(bytes);validate(obj);
  source=s;active=a;text=decode(bytes);original=obj;data=clone(obj);
  history=[];future=[];index=data.AmmoRack||data.AmmoRacks?data.OBB?.length||0:0;
  $('path').textContent=a.p;$('search').value='';$('solo').checked=false;
  try{await preview()}catch(e){console.warn(e);issues.push('模型读取失败：'+e.message)}
  previewIssues=issues.slice();switchMode('translate');fit()
 }finally{loading=false;document.querySelector('main').inert=false;syncSource();status()}
}
async function activate(s,isProject=false){
 addSource(s);if(isProject)project=s;
 await open(s,s.entries.find(e=>e.id===(active?.id||'zbd04a'))||s.entries[0],true)
}
$('search').oninput=filter;
$('search').onkeydown=guard(e=>{if(e.key==='Enter'){
 const opt=[...$('vehicles').options].find(o=>!o.disabled);
 if(opt)return open(source,source.entries[opt.value])
}});
$('vehicles').onchange=guard(()=>open(source,source.entries[$('vehicles').value]));
$('source').onchange=guard(()=>{const s=sources[$('source').value];return open(s,s.entries.find(e=>e.id===active.id)||s.entries[0])});
for(const k of ['project','folder'])$(k).onclick=guard(async()=>{
 if(!allow())return;
 if(!window.showDirectoryPicker)throw Error('请选择桌面版 Chrome 或 Edge 打开本地 HTML，或使用 JSON / ZIP');
 await activate(await folder(await showDirectoryPicker({id:k}),k==='project'),k==='project')
});
$('file').onclick=guard(async()=>{
 if(!allow())return;
 if(window.showOpenFilePicker){
  const [h]=await showOpenFilePicker({types:[{description:'载具 JSON 或数据包 ZIP',accept:{'application/json':['.json'],'application/zip':['.zip']}}]});
  await activate(await single(await h.getFile(),h))
 }else{
  const input=document.createElement('input');input.type='file';input.accept='.json,.zip';
  input.onchange=guard(async()=>activate(await single(input.files[0])));input.click()
 }
});
$('help').onclick=()=>$('guide').showModal();
import {parseTree,findNodeAtLocation} from 'jsonc-parser';
const same=(a,b)=>JSON.stringify(a)===JSON.stringify(b);
function output(){
 validate(data);
 const bom=text.startsWith('\uFEFF')?'\uFEFF':'',body=text.slice(bom.length),tree=parseTree(body);
 const indent=body.match(/\n([ \t]+)"/)?.[1]||'  ',eol=body.includes('\r\n')?'\r\n':'\n';
 const formattingOptions={insertSpaces:!indent.includes('\t'),tabSize:indent.length,eol};
 const edits=[],structural=[];
 function delta(a,b,path){
  if(same(a,b))return;
  if(a===undefined||b===undefined){structural.push([path,b]);return}
  if(a&&b&&typeof a==='object'&&typeof b==='object'&&Array.isArray(a)===Array.isArray(b)&&
    (!Array.isArray(a)||a.length===b.length)){
   for(const k of new Set([...Object.keys(a),...Object.keys(b)]))delta(a[k],b[k],[...path,Array.isArray(a)?+k:k]);return
  }
  const node=findNodeAtLocation(tree,path);
  const padding=indent.repeat(path.length);
  edits.push({offset:node.offset,length:node.length,content:JSON.stringify(b,null,indent).replaceAll('\n',eol+padding)})
 }
 delta(original,data,[]);
 let result=applyEdits(body,edits);
 for(const [path,b] of structural)result=applyEdits(result,modify(result,path,b,{formattingOptions}));
 const canonical=x=>JSON.stringify(x,(_,v)=>v&&typeof v==='object'&&!Array.isArray(v)?Object.fromEntries(Object.keys(v).sort().map(k=>[k,v[k]])):v);
 if(canonical(JSON.parse(result))!==canonical(data))throw Error('回读校验失败，已停止保存');
 return bom+result
}
$('export').onclick=guard(()=>{
 if(!active||loading)return;
 const url=URL.createObjectURL(new Blob([output()],{type:'application/json'})),link=document.createElement('a');
 link.href=url;link.download=active.handle?.name||active.p.split('/').pop();link.click();setTimeout(()=>URL.revokeObjectURL(url),30000)
});
$('save').onclick=guard(async()=>{
 if(loading||!active.handle||!changed())return;
 const result=output(),h=active.handle;
 if(!confirm('覆盖 '+source.name+' 中的 '+h.name+'？\n'+active.p+'\n如需备份，请先另存原文件。'))return;
 loading=true;document.querySelector('main').inert=true;
 try{
  if(await h.requestPermission({mode:'readwrite'})!=='granted')throw Error('没有写入权限，请导出 JSON');
  if(decode(await active.read())!==text)throw Error('文件已在外部更改，请先导出当前编辑再重新打开');
  const writer=await h.createWritable();
  try{await writer.write(result);await writer.close()}catch(e){await writer.abort().catch(()=>{});throw e}
  text=result;original=clone(data)
 }finally{loading=false;document.querySelector('main').inert=false;status()}
 msg('已保存 '+h.name)
});
window.addEventListener('beforeunload',e=>{if(changed()){e.preventDefault();e.returnValue=true}});
window.addEventListener('keydown',e=>{
 if($('guide').open)return;
 const k=e.key.toLowerCase(),ctrl=e.ctrlKey||e.metaKey;
 if(ctrl&&k==='s'){e.preventDefault();if(!loading&&!dragging){e.target.blur();$(active.handle?'save':'export').click()}return}
 if(loading||dragging||e.target.matches('input,select'))return;
 if(ctrl){if(['z','y'].includes(k)){e.preventDefault();$(k==='y'||e.shiftKey?'redo':'undo').click()}return}
 if(['w','e','r'].includes(k))switchMode({w:'translate',e:'rotate',r:'scale'}[k]);
 if(k==='f')fit(true);if(k==='delete')$('remove').click()
});
guard(()=>activate(builtin))();
