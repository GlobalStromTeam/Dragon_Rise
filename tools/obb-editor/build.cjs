const fs=require('fs'),path=require('path'),z=require('zlib');
const dep=fs.existsSync(__dirname+'/node_modules/esbuild')?require:require('module').createRequire(path.resolve(__dirname,'../../build/obb-deps/package.json'));
const es=dep('esbuild');
const root=path.resolve(__dirname,'../..'),res=root+'/src/main/resources/',ns='dragonrise_reforge',base=res+'data/'+ns+'/sbw/vehicles/';
const read=f=>fs.readFileSync(f,'utf8').replace(/^\uFEFF/,'');
const db={},files={};
function pack(p){
 if(!files[p]&&fs.existsSync(res+p))files[p]=z.deflateRawSync(fs.readFileSync(res+p),{level:6}).toString('base64');
}
for(const f of fs.readdirSync(base).filter(s=>s.endsWith('.json'))){
 const id=f.slice(0,-5),data='data/'+ns+'/sbw/vehicles/'+f,meta='assets/'+ns+'/sbw/vehicles/'+f;
 pack(data);pack(meta);db[id]=data;
 const config=files[meta]?JSON.parse(read(res+meta)):{};
 const m=config.Models?.[0]||config.Model||{};
 for(const url of [m.Model||ns+':models/bedrock/vehicle/'+id+'.geo.json',m.Texture||ns+':textures/entity/'+id+'.png']){
  if(typeof url==='string'&&url.startsWith(ns+':')&&!url.includes('..'))pack('assets/'+url.replace(':','/'));
 }
}
const deps=path.dirname(path.dirname(path.dirname(dep.resolve('fflate'))));
const js=es.buildSync({entryPoints:[__dirname+'/editor.js'],bundle:true,minify:true,write:false,nodePaths:[deps],legalComments:'inline'}).outputFiles[0].text;
const notices=['three','fflate','jsonc-parser'].map(p=>{const dir=deps+'/'+p;return p+'\n'+read(dir+'/'+fs.readdirSync(dir).find(n=>/^license/i.test(n)))}).join('\n');
const out=__dirname;
fs.mkdirSync(out,{recursive:true});
fs.writeFileSync(out+'/OBB-Editor.html',read(__dirname+'/ui.html').replace('/*BUNDLE*/',()=>('window.pack='+JSON.stringify({db,files})+';'+js).replace(/<\/script/gi,'<\\/script'))+'\n<!--'+notices.replaceAll('--','- -')+'-->');
console.log(Object.keys(db).length,Object.keys(files).length,out);
