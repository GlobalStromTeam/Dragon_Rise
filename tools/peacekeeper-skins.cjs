// Original 32x32 peacekeeper uniforms. Each character below is a hand-painted texel.
// Run with Node and sharp. No image inputs. Paths are relative to the repository root.
const fs = require('node:fs');
const sharp = require('sharp');
const out = 'src/main/resources/assets/dragonrise_reforge/textures/entity/peacekeeper';
fs.mkdirSync(out, {recursive: true});

// cloth, camouflage, webbing, boots, face and hair tones
const palettes = {
 france:    ['a39472 676a48 464e35 514232 302f29','ad966e 877652 68573c 473e2c 282b22','826948 5b4b38 393028','eac19b cd9772 a97557 805140 654735 46372d 654b33 866243'],
 italy:     ['a18b62 807746 555f39 705037 352f25','a99f72 847b53 625939 45412c 252820','97714c 6b523b 403330','dcad81 c18b65 976346 74452f 4e392a 302520 3a3028 52402e'],
 china:     ['c2b090 939075 6b7158 71634c 414942','928d66 666d4a 4a5536 343e2b 232a22','aa916b 816b4e 534333','edbc91 d49f74 b47c59 86553e 7d553a 302822 222325 393638'],
 indonesia: ['969866 607b48 38593e 735038 292f26','7d8851 55663c 384c32 253627 18231e','4f4b3e 34332e 20211e','d7a06e b67b51 915d40 73422e 66412e 35231c 202121 373330'],
 nepal:     ['acac80 73845c 3c5341 684638 2e3430','777b59 555f45 3a4636 28352e 191f1e','575649 373832 21231e','e0ab79 c58b60 a56944 76452e 67432e 392921 252424 42332b'],
 ghana:     ['b3aa6b 798649 475936 745537 302e25','969458 757542 525634 393e27 23291c','514a3b 342f29 211f1d','ae7952 8c573c 71412e 542e23 502e24 34201e 201d1c 362b25']
};
const flags = {
 france:['RWWA','RWWA','RWWA'], italy:['GWWA','GWWA','GWWA'],
 china:['YAAA','AAAA','AAAA'], indonesia:['AAAA','WWWW','WWWW'],
 nepal:['RAR0','RWAR','RAR0','RWAR'], ghana:['AAAA','YkYY','GGGG']
};
const front = {
 france:['hhHHHHhh','HhhHHhHH','HSSssSSH','teesteet','sEissiEs','ssSttSss','ftsmmstf','FffttffF'],
 italy:['hHHhhHhH','HHHhHHHH','HhsSSshH','HeesteeH','tEissiEt','fsSttSsf','FffmmffF','FFFFfFFF'],
 china:['hHHhHHhh','HHHHHHHH','HssSSssH','teesseet','sEissiEs','sSSstSSs','tssmmsst','utsssstu'],
 indonesia:['HhHHHhhH','hHHHHHHH','HHssSsHH','teesteet','sEissiEs','sSsttSSs','tsfmmfst','utsssstu'],
 nepal:['hHHHhhHH','HHhHHHHH','HtssSssH','teesteet','sEissiEs','sSSttSss','tfemmeft','uttssttu'],
 ghana:['HHhHhHHH','hHHHHhhH','HtsssssH','teesteet','sEissiEs','sSSstSSs','tssmmsst','utttsttu']
};
const side = {
 france:['HHhhhHHH','hHHHhhHH','sHHHHHHH','sHhhHHHH','sstSsHhH','ssStshHH','fssstttt','Ffftttuu'],
 italy:['HHhHHhhH','hhHHHhHH','sHHHHHHH','sHhHHHHH','sftSsHHH','sfSttHhH','ffsetttt','FFftttuu'],
 china:['HHhhHHHH','hHHHHHhH','sHHHHHHH','sHHHHHHH','sstSsHHH','ssSttHHH','tssssttt','uttsttuu'],
 indonesia:['HHhHHhhH','HHHHHHHH','sHHHHHHH','sHHHHHHH','sstStHHH','ssSttHHH','tssstttt','utttttuu'],
 nepal:['HHhHHHhH','hHHHHHHH','sHHHHHHH','sHHHHHHH','sstSsHHH','ssSttHhH','ttsstttt','utttttuu'],
 ghana:['hHHHhHHH','HHHhHHHH','sHHHHHHH','sHhhHhHH','sstSsHHH','ssStthhh','ttsssttt','utttttuu']
};
// Fabric masks run across sleeve fronts and both outer faces. The four palette indices form the disruptive print.
const camo = {
 france:    ['110022111100','231142110013','233114402233','112221140021','001331124411','312330112244','341100213332','221144022311','032114400211'],
 italy:     ['201311230120','113201103212','331144012311','421230112201','102130431312','213401220313','330214113122','112331400211','020314232014'],
 china:     ['110012220010','200312113310','211332011112','401201002201','221104413100','113304111220','002241331102','110022001133','312110222413'],
 indonesia: ['212301124212','112233122041','340111022331','231241310220','120224211302','401332203111','110214110342','231041223110','321112411223'],
 nepal:     ['130011232214','211234402231','042311212003','440113300124','312224111042','231402311220','121103342221','033211023113','401331120022'],
 ghana:     ['112004411022','211303302411','024411123330','301123322110','430232111224','114411012303','221040313220','031124221003','404211003112']
};
const vests = {
 france:    ['ABtsstBA','DBBttBBD','ACBZZBCA','BCDBBDCD','BDCCCCDB','DABABABD','DBCBCBCD','DCBCBCBD','DCDCDCDD','CBEDEBBC','EEEDDEEE','2C1BB2C1'],
 italy:     ['BBtsstBB','CBZttZBC','BADCCDAA','DCDABBCD','CCCAACCB','DABBABAD','CBCDBDBC','CCBCBCBC','DDCDCDDD','CAEDDEAC','EEEBBEEE','1C23C121'],
 china:     ['2BtsstB2','BAZttZAB','DCBZZBCD','CBDCCDBC','DBBBDDCD','DABABABD','DBDBDBDD','DCBCBCBD','DCDCDCDD','BBEDDEBB','EEEAAEEE','0C21C112'],
 indonesia: ['CBtsstBC','DBBZZBBD','CACAABBC','CDDDCDAC','BDDBBCDC','DBAABABD','DCCDBBCD','DCCDBBCD','DDDDCDDD','BCDEEDCB','EEEBBEEE','2B113B21'],
 nepal:     ['BBtsstBB','CBZttZBC','ACBZZBCA','CCDBBDCE','DDBCCCDE','DABABABD','DBDCBCBD','DCDCDCBD','DDCDCDDD','CBDDEDBC','EEEAAEEE','3B11C212'],
 ghana:     ['ABtsstBA','CBZttZBC','BCBZZBCA','DBCACBCD','DCBBACCD','DABBAABD','DBCCBBCD','DCBCCBCD','DDCDCDDD','ACDDEDCA','EEEBBEEE','1B203B21']
};
const trousers = {
 france:['1C1133D110210122','0121331201121321','2314100222331122','1224113044111331','3101124432112212','0441133322100013','1322110001233422','3310214331020044','2133001422101332'],
 italy:['2131231201243210','1203034122112134','3122043113204312','1423120013213210','2021124433012132','4310213010232431','1213402114322013','2323140214203411','1342013321113021'],
 china:['2201100211120013','2011320001122231','1344103211233301','3111044133120122','0232112220013322','0112344103101144','3021143320122200','3012201121132200','1100220411330121'],
 indonesia:['1112321222043124','3211431122011342','4100213323114421','1234022304111122','2312010421123322','1442123011422310','3120113223142211','1223431012024113','2331144223013312'],
 nepal:['2231100334421310','3211431112001211','0211243021022341','1431033222111301','0211240112433021','3443112103322104','0302241112014422','1211134332110211','4130121132201123'],
 ghana:['1400113312024022','1321042211433201','2110230012243311','0422111334110212','3124003112033011','2331012412211402','0014312321113422','2011411033122231','3211042211410031']
};
function paint(country,helmet) {
 const data=Buffer.alloc(32*32*4);
 const palette={W:'f3f2df',R:'204a8c',r:'c03936',G:'26724b',Y:'f5ca4f',Z:'49abd7',z:'2b83b4',q:'23739f',Q:'19547d',V:'72cae8',v:'b3e1eb',k:'191b1b',i:'282321',e:'392d27',m:'884e3b',E:'eae6d1',g:'414747',a:'abb3ad',K:'252929',L:'3e4141',M:'171a1b',o:'6b6c62'};
 for(const [i,keys] of ['01234','ABCDX','bpj','SstufFHh'].entries()){
  let cols=palettes[country][i].split(' ');[...keys].forEach((c,j)=>palette[c]=cols[j]);
 }
 palette.m=country=='ghana'?'482821':'814836';
 const pixel=(x,y,c)=>{if(!palette[c])throw Error('missing '+c);let k=(y*32+x)*4;data.writeUInt32BE(parseInt(palette[c]+'ff',16),k)};
 const stamp=(x,y,...rows)=>{for(const [r,row] of rows.entries()){if(row.length!==rows[0].length||x+row.length>32||y+r>=32)throw Error(country+' '+x+','+(y+r)+' '+row);[...row].forEach((c,i)=>{if(c!='.')pixel(x+i,y+r,c)})}};
 stamp(0,0,...front[country]);stamp(8,0,...side[country]);
 stamp(16,0,'hhHHHhHH','HHhHHHHh','HHHHHHHH','hHHhHHHH','HHHHHHHH','HhhhhhhH','utthhttu','uuttttuu');
 stamp(24,0,'HHhhHHHH','hhhHHhhH','HHHhHhhH','HHHhHHHH','HhhHHHhH','hHHHHHhH','HHhhHHHH','HHHHhhHH');
 if(helmet) {
  stamp(0,0,'zZVVVVZz','ZZZZZZZZ','qzzzzzzq','Q......Q','g......g','g......g','L......L','.g....g.');
  stamp(8,0,'WZWZWZZW','WZWZWWZW','WWWZWZWW','qzzzzzzq','..gKLLK.','..gKggK.','..L.KK..','.L......');
  stamp(16,0,'zZZVVZZz','ZZZZZZZZ','zzZZZZzz','qqzzzzqq','KQgKKgQK');
  stamp(24,0,'zzZZZZzz','zZZZZZZz','ZZZVVZZZ','ZZVVVVZZ','ZZVVVVZZ','ZZZVVZZZ','zZZZZZZz','zzZZZZzz');
 }
 if(country==='france'||country==='indonesia'){
  stamp(0,4,'KavLKvaK','.KK..KK.');
  stamp(8,4,'KKKK....');
 }
 if(!helmet&&country==='italy')stamp(0,1,'KagKKgaK','.KKhhKK.');
 if(!helmet&&country==='nepal')stamp(8,3,'....K...','..LgLK..','..KKgK..','..LK....','.L......');
 // Plate carrier, ID tab, shoulder microphone, lower utility belt.
 stamp(0,8,...vests[country].map(row=>row.replaceAll('E','X')));
 stamp(8,8,'AB2222BA','CBAAAABC','DCBBBBCD','zZZZZZZz','WzWzWzzW','WzWzWWzW','WzWzWzWW','WWWzWzzW','DCBCCBCD','DDCCCCDD','kggDDggk','11321231');
 stamp(16,8,'2131','BCAB','CDAC','BBBC','CDDD','BBBC','CDDD','BABC','CCDC','DDDD','gkkg','4312');
 stamp(20,8,...camo[country]); stamp(20,17,'KggKKggKKggK','LLgLLKgLLKgL','MKKMMKKMMKKM');
 stamp(24,9,...flags[country].map(s=>s.replaceAll('A','r')));
 stamp(28,9,'zZZz','ZvvZ','ZvvZ','qzzq');
 stamp(20,14,'CCCC','BCCD');
 if(['france','ghana','nepal'].includes(country))stamp(0,10,'gK','Kg','kK','g.');
 else stamp(6,10,'gK','KK','Kg','.g');
 if(country==='china')stamp(2,11,'rr.','Yrr');
 if(country==='france')stamp(2,11,'RWr');
 if(country==='italy')stamp(3,11,'GWr');
 if(country==='indonesia')stamp(3,11,'rrr','WWW');
 if(country==='ghana')stamp(3,11,'rrr','YkY','GGG');
 if(country==='nepal')stamp(2,11,'Rr.','RWr','Rr.');
 if(!helmet){stamp(20,12,'zZZz','qzzq');stamp(28,13,'zZZz');}
 stamp(0,20,...trousers[country]);
 stamp(8,22,'CABC','BBBC','CBCB','DCCD');
 if(['france','china','italy'].includes(country))stamp(0,25,'DAAD','CBBC','DCCD');
 else stamp(0,25,'2112','0330','2431');
 stamp(0,29,'pbppppppbppppppp','bbbpjppjppbbpppp','jjjjjjjjjjjjjjjj');
 stamp(16,20,'BAtsssAB','BstuustB','BsuttusB','BCBBBBCB');
 stamp(16,24,'11102231','12310022','21CCBB23','00233211');
 stamp(16,28,'0112KLLK','3412LggL','2311LKKL','1203KKMK');
 stamp(24,20,'1312jjjj','2131jppj','0132jjjj','2113jppj');
 stamp(24,24,'uuttttuu','uttssttu','utsssstu','ttsssstt','tttttttt','uttttttu','uuttttuu','uuuuuuuu');
 for(let i=3;i<data.length;i+=4)if(data[i]!=255)throw Error(country+' missing pixel '+i);
 return data;
}
(async()=>{
 for(const country of Object.keys(palettes)) for(const helmet of [true,false]){
   const name='peacekeeper_'+country+(helmet?'':'_unhelmeted');
   const pixels=paint(country,helmet);
   await sharp(pixels,{raw:{width:32,height:32,channels:4}}).png({compressionLevel:9}).toFile(out+'/'+name+'.png');
 }
})().catch(e=>{console.error(e);process.exitCode=1});
