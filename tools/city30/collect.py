"""Final packaging and cross-checks. Run after release, CityCheck, check_world, poster and Gradle resources."""
from release import *
import re
audit=json.loads((WORK/'world_audit.json').read_text(encoding='utf8'))
log=(WORK/'natural.log').read_text(encoding='utf8')
export_log=(WORK/'export2.log' if (WORK/'export2.log').exists() else WORK/'export.log').read_text(encoding='utf8')
assert 'NATIVE_DONE' in log and 'ERROR' not in log and 'MISSING' not in log
assert log.count('checked=9/9')==3 and 'FIND 1' in log
assert 'BUILD SUCCESSFUL' in (WORK/'gradle2.log').read_text(encoding='utf8')
files=[f for f in RES.rglob('*') if f.is_file()]
with zipfile.ZipFile(OUT/PACK) as pack:
    assert pack.testzip() is None
    assert len(pack.namelist())==len(files)+1
    for f in files:
        name=f.relative_to('src/main/resources')
        assert (Path('build/resources/main')/name).read_bytes()==f.read_bytes()==pack.read(name.as_posix()),str(f)
objects=json.loads((OUT/'cities.json').read_text(encoding='utf8'))
checks={'game':'Minecraft Java 1.20.1','seed':0,'preset':'normal','scope':'Generated town footprints and sampled points in a separate test world. No existing saves changed.',
        'resourceFiles':len(files),'commands':[],'worldChecks':[]}
for line in log.splitlines():
    if 'CHAT The nearest' in line:
        result=line.split('CHAT ')[1]
        if result not in checks['commands']:checks['commands'].append(result)
assert len(checks['commands'])==4
for a,info in zip(audit,objects):
    n=a['city']
    assert info['id']=='drcity:'+n and ('NBT + Litematica match '+n+' ') in export_log
    assert (RES/'structures'/(n+'.nbt')).read_bytes()==(OUT/'nbt'/(n+'.nbt')).read_bytes()
    assert a['differences']=={},a['differences']
    for label,x,y,z,floor,feet,head in a['points']:
        assert all(v in ('air','cave_air','grass','fern') or v.endswith('_carpet') for v in (feet,head)),(n,label,feet,head)
    checks['worldChecks'].append(dict(id=n,rotation=a['rotation'],bounds=a['extent'],checkedBlocks=a['cells'],mismatchedTypes=a['differences'],clearLocations=len(a['points']),foundationChecks=9))
(OUT/'checks.json').write_text(json.dumps(checks,ensure_ascii=False,indent=2),encoding='utf8')
dest=OUT/'City30_Collection.zip'
with zipfile.ZipFile(dest,'w',zipfile.ZIP_DEFLATED,compresslevel=6) as z:
    for fn in ['README.md',PACK,'Preview.png','City_Atlas.pdf','checks.json','cities.json']:z.write(OUT/fn,fn)
    for folder,ext,n in [('plates','png',4),('nbt','nbt',3),('litematic','litematic',3),('views','png',3)]:
        fs=sorted((OUT/folder).glob('*.'+ext))
        assert len(fs)==n
        for f in fs:z.write(f,f.relative_to(OUT).as_posix())
with zipfile.ZipFile(dest) as z:assert len(z.namelist())==19 and z.testzip() is None
print('Released',dest,dest.stat().st_size,checks['worldChecks'])
