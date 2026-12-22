"""Collect validated outputs. Run after the isolated vanilla GameTest pass."""
from towns import *
import re,json,zipfile,csv
from shutil import copyfile
log=Path('build/cw_atlas/towns.log').read_text(encoding='utf8',errors='replace')
matches=re.findall(r'CHECK_TOWN (\w+) first=\S+ cells=(\d+) changed=(\d+) stateChanges=(\d+) missingEntities=(\d+)/(\d+)',log)
rings=re.findall(r'RING_TEST (\w) commands=(\d+) nonAir=(\d+) mismatch=(\d+)',log)
ids={row['template'].split(':')[1] for row in json.loads((OUT/'towns.json').read_text(encoding='utf8'))}
assert len(matches)==len(ids)==36 and {m[0] for m in matches}==ids
assert all(c==s==e=='0' for i,n,c,s,e,b in matches)
assert len(rings)==3 and all(cmd=='17' and err=='0' for r,cmd,n,err in rings)
assert 'All 36 required tests passed' in log
assert len(list((OUT/'plates').glob('*.png')))==8
with zipfile.ZipFile(OUT/PACK) as z:
    assert z.testzip() is None
    for i in ids:
        assert z.read('data/drtown/structures/'+i+'.nbt')==(OUT/'nbt'/(i+'.nbt')).read_bytes()
        assert (OUT/'litematic'/(i+'.litematic')).is_file()
    for r in 'mea':assert len(z.read('data/drtown/functions/'+r+'_ring.mcfunction').splitlines())==17
with (OUT/'checks.csv').open('w',encoding='utf-8-sig',newline='') as f:
    w=csv.writer(f)
    w.writerow(['Java 1.20.1 GameTest','检查格数','方块差异','状态差异','缺失方块实体','方块实体总数'])
    w.writerows(matches)
    w.writerow([])
    w.writerow(['环路实测','放置命令数','非空气方块数','方块差异'])
    w.writerows(rings)
copyfile(TEMP/'00_Overview_proof.png',OUT/'Preview.png')
dest=OUT/'Town_Collection.zip'
with zipfile.ZipFile(dest,'w',zipfile.ZIP_DEFLATED,compresslevel=6) as z:
    for fname in ['README.md',PACK,'Town_Atlas.pdf','Preview.png','templates.csv','materials.csv','towns.json','checks.csv']:
        z.write(OUT/fname,fname)
    for folder,ext,n in [('plates','png',8),('nbt','nbt',36),('litematic','litematic',36)]:
        files=sorted((OUT/folder).glob('*.'+ext))
        assert len(files)==n
        for f in files:z.write(f,f.relative_to(OUT).as_posix())
with zipfile.ZipFile(dest) as z:
    assert z.testzip() is None and len(z.namelist())==88
print('cells',sum(int(m[1]) for m in matches),'entities',sum(int(m[-1]) for m in matches))
print('rings',rings,'archive',dest,dest.stat().st_size)
