"""Run from repository root after Forge builds, world audit, artwork and book."""
from pathlib import Path
import json,zipfile,shutil,hashlib
from collections import Counter

out=Path('art/city300')
assets=Path('src/main/resources')
work=Path('build/city300')
jar=out/'Three_Cities-2.1.0-Forge-1.20.1.jar'
archive=out/'City300_Collection.zip'
built=Path('tools/city300/forge/build/reobfJar/output.jar')

def package():
    with zipfile.ZipFile(built) as mod:
        names=mod.namelist()
        assert mod.testzip() is None and len(names)==len(set(names))
        assert 'META-INF/mods.toml' in names and 'pack.mcmeta' in names
        assert any(n.endswith('/CityLocator.class') for n in names)
        assert b'run drcity find' in mod.read('data/drcity/functions/find.mcfunction')
        assert not any('WorldCheck' in n or 'CampCheck' in n or n.endswith('/probe.nbt') for n in names)
        assert b'version="2.1.0"' in mod.read('META-INF/mods.toml')
        assert b'drcity camp' in mod.read('data/drcity/functions/camp.mcfunction')
        assert len([k for k in names if k.startswith('data/drcity/camps/') and k.endswith('.nbt')])==3
        assert len([k for k in names if k.startswith('data/drcity/layouts/') and k.endswith('.nbt')])==12
        for path in (assets/'data/drcity').rglob('*'):
            if not path.is_file():continue
            key=path.relative_to(assets).as_posix()
            assert mod.read(key)==path.read_bytes()==(Path('build/resources/main')/key).read_bytes(),key
        classes=[n for n in names if n.endswith(('/CityStructure.class','/CityPiece.class','/CampPiece.class','/CampStructure.class','/CampPlanner.class'))]
        assert len(classes)==5
        for n in classes:assert b'm_' in mod.read(n)
        piece=mod.read(next(n for n in classes if n.endswith('CityPiece.class')))
        layout=mod.read(next(n for n in names if n.endswith('CityPiece$Layout.class')))
        assert b'Approaches' in piece and b'Fade' in layout
    shutil.copyfile(built,jar)
    print('Forge',jar.stat().st_size,hashlib.sha256(jar.read_bytes()).hexdigest())
    stats=json.loads((out/'generation.json').read_text(encoding='utf8'))
    assert len(stats)==3 and all(q['roads']==12 and not (q['obstructed'] or q['changes'] or q['unexpectedWater']) for q in stats)
    assert all(q['footprintWithinOne']==q['footprintEdgePairs'] and len(q['approachLimits'])==4 for q in stats)
    for q in stats:
        assert (out/'maps'/(q['name']+'.png')).stat().st_mtime >= (out/'generation.json').stat().st_mtime
    assert (out/'City300_Atlas.pdf').stat().st_mtime>=max(f.stat().st_mtime for f in (out/'maps').glob('*.png'))
    for p in out.glob('*.json'):
        if p.name=='generation.json':continue
        cfg=json.loads(p.read_text(encoding='utf8'))
        kinds=Counter(a['kind'] for a in cfg['districts'])
        assert len(cfg['districts'])==20 and kinds['yard']==2 and kinds['mills']==2
        assert all(kinds[k] for k in ['mall','sports','school','clinic','garden','old'])
        assert all(q['id'] in [1,2,3,4,5,6,10,11,15,16,17,18,19,20] for q in cfg['districts'] if q['kind'] in ('mills','yard'))
        assert 'BLOCKED' not in (work/(p.stem+'_walk.log')).read_text(encoding='utf8')
    files=[jar,out/'README.md',out/'Preview.png',out/'Terrain.png',out/'City300_Atlas.pdf']
    files+=sorted(out.glob('*.json'))
    for folder in ('litematic','maps','views'):
        paths=sorted((out/folder).glob('*'))
        assert len(paths)==3
        files+=paths
    camps=Path('art/peace_atlas')
    checked=json.loads((camps/'worldgen.json').read_text(encoding='utf8'))['camps']
    assert {c['style'] for c in checked}=={'elms','oasis','market'}
    assert all(c['gates']==2 and c['towers']==6 and c['distance']<=1000 and not c['differences'] for c in checked)
    with zipfile.ZipFile(archive,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=7) as z:
        for f in files:z.write(f,f.relative_to(out).as_posix())
        for name in ('worldgen.json','CampWorld.png'):z.write(camps/name,'camps/'+name)
    with zipfile.ZipFile(archive) as z:
        assert z.testzip() is None and len(z.namelist())==29 and z.read(jar.name)==built.read_bytes()
    print('Collection',len(files)+2,archive.stat().st_size)
    print('Test totals',{k:sum(q[k] for q in stats) for k in ('roads','testedPositions','blocks','footprintEdgePairs','footprintWithinOne','unexpectedWater')})
if __name__=='__main__':package()
