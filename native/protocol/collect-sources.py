#!/usr/bin/env python3
"""Archive exact build-module source trees and license notices; no credentials."""
import hashlib, json, pathlib, subprocess, sys, tarfile
root = pathlib.Path(sys.argv[1]).resolve(strict=True)
out = pathlib.Path(sys.argv[2]).resolve(strict=True)
raw = subprocess.check_output(['go','list','-mod=readonly','-deps','-json','./littlebridge'],cwd=root,text=True)
decoder=json.JSONDecoder(); pos=0; modules={}
while pos<len(raw):
    while pos<len(raw) and raw[pos].isspace(): pos+=1
    if pos==len(raw): break
    obj,end=decoder.raw_decode(raw,pos);pos=end
    mod=obj.get('Module',{})
    if not mod or mod.get('Main'): continue
    effective=mod.get('Replace',mod)
    if not effective.get('Dir') or not effective.get('Version'): raise RuntimeError('non-versioned module')
    modules[(effective['Path'],effective['Version'])]=effective
archive=out/'protocol-module-sources.tar.gz'
if archive.exists(): raise RuntimeError('source archive already exists')
records=[];notices=[]
with tarfile.open(archive,'x:gz',compresslevel=9) as tar:
    for (name,version),mod in sorted(modules.items()):
        source=pathlib.Path(mod['Dir']).resolve(strict=True)
        archive_root='modules/'+name+'@'+version
        record={'module':name,'version':version,'go_sum':mod.get('Sum',''),'archive_path':archive_root,'files':0,'licenses':[]}
        for file in sorted(source.rglob('*')):
            if file.is_symlink(): raise RuntimeError('unexpected module symlink')
            if not file.is_file(): continue
            relative=file.relative_to(source).as_posix()
            tar.add(file,arcname=archive_root+'/'+relative,recursive=False)
            record['files']+=1
            if file.name.lower().startswith(('license','licence','copying','notice')):
                data=file.read_bytes()
                if len(data)>2*1024*1024: continue
                try: text=data.decode('utf-8')
                except UnicodeDecodeError: continue
                record['licenses'].append({'path':relative,'sha256':hashlib.sha256(data).hexdigest()})
                notices.append('\n=== '+name+'@'+version+'/'+relative+' ===\n'+text+'\n')
        if not record['licenses']: raise RuntimeError('missing module license: '+name)
        records.append(record)
(out/'protocol-module-sources.json').write_text(json.dumps({'modules':records,'archive_sha256':hashlib.sha256(archive.read_bytes()).hexdigest(),'archive_bytes':archive.stat().st_size},indent=2)+'\n')
(out/'protocol-dependency-licenses.txt').write_text('Notices for exact Go modules used by the Little protocol library.\n'+''.join(notices))
print('Archived source and notices for',len(records),'pinned modules; bytes',archive.stat().st_size)
