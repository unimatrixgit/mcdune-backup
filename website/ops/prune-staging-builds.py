#!/usr/bin/env python3
"""Bounded staging retention. Dry-run by default; never follows deletion targets."""
import argparse, fcntl, json, os, pathlib, re, shutil, stat, time
from contextlib import contextmanager
ROOT=pathlib.Path('/mnt/HC_Volume_107481500/dunegit/ci/deploy-user/ci-deploy/artifacts')
CI=pathlib.Path('/home/dunedeploy/ci-deploy')
APP=pathlib.Path('/home/dunerealms/apps/dunerealms')
STATE=pathlib.Path('/mnt/HC_Volume_107481500/dunegit/ci/promotion')
SHA=re.compile(r'[0-9a-f]{40}')
TEMP=re.compile(r'\.([0-9a-f]{40})\.tmp\.([1-9][0-9]*)')
REQUIRED=('dist/server/index.js','node/start.mjs','control-panel/start.mjs','package.json')

@contextmanager
def publication_lock(state):
    path=state/'safe-lock'
    fd=os.open(path,os.O_RDONLY|os.O_NOFOLLOW)
    try:
        try:fcntl.flock(fd,fcntl.LOCK_EX|fcntl.LOCK_NB)
        except BlockingIOError:
            yield False
        else:yield True
    finally:os.close(fd)

def walk_metadata(directory,mountpoints=()):
    """No symlink traversal; allocated bytes with multiply-linked files excluded."""
    total=0;links=[];devices=set()
    def failure(error):raise error
    device=directory.stat().st_dev
    for base,dirs,files in os.walk(directory,followlinks=False,onerror=failure):
        for name in list(dirs)+files:
            p=pathlib.Path(base)/name;s=p.lstat();devices.add(s.st_dev)
            if stat.S_ISLNK(s.st_mode):links.append(p)
            elif name in dirs and (s.st_dev!=device or p in mountpoints or os.path.ismount(p)):
                dirs.remove(name)
            elif s.st_nlink<=1:total+=getattr(s,'st_blocks',0)*512
    return total,links,devices

def process_paths(proc):
    """Return paths only, never process command lines or environment secrets."""
    paths=[];warnings=[]
    def reference(p):
        try:paths.append(pathlib.Path(os.readlink(p).removesuffix(' (deleted)')))
        except FileNotFoundError:pass
        except OSError as e:
            if p.parent.exists():warnings.append('process inspection denied: '+str(p))
    for pid in proc.iterdir():
        if not pid.name.isdecimal():continue
        for key in ('cwd','root','exe'):reference(pid/key)
        try:
            for fd in (pid/'fd').iterdir():reference(fd)
            text=(pid/'maps').read_text()
            for line in text.splitlines():
                parts=line.split(None,5)
                if len(parts)==6 and parts[5].startswith('/'):paths.append(pathlib.Path(parts[5].removesuffix(' (deleted)')))
            # Absolute argv paths may be referenced before a file is opened.
            for arg in (pid/'cmdline').read_bytes().split(b'\0'):
                value=arg.decode('utf8','surrogateescape')
                if value.startswith('/'):paths.append(pathlib.Path(value))
                elif '=/' in value:paths.append(pathlib.Path(value.split('=',1)[1]))
        except FileNotFoundError:pass
        except OSError:
            if pid.exists():warnings.append('process inspection incomplete: '+pid.name)
    return paths,warnings

def mounts(proc):
    text=(proc/'self/mountinfo').read_text()
    return [pathlib.Path(re.sub(r'\\([0-7]{3})',lambda m:chr(int(m[1],8)),line.split()[4])) for line in text.splitlines()]

def plan(root=ROOT,ci=CI,app=APP,state=STATE,proc=pathlib.Path('/proc'),now=None):
    now=time.time() if now is None else now
    try:mountpoints=mounts(proc);mount_errors=[]
    except (OSError,ValueError,IndexError):mountpoints=[];mount_errors=['mount inventory incomplete']
    guards=[]
    for p in (ci/'pending-commit',ci/'built-commit',state/'deployed',state/'previous-release',app/'current',app/'releases'):
        try:
            s=p.lstat();identity=[s.st_dev,s.st_ino,s.st_mtime_ns]
        except OSError:identity=None
        guards.append({'path':str(p),'identity':identity})
    metadata={}
    def inspect(p):
        if p not in metadata:metadata[p]=walk_metadata(p,mountpoints)
        return metadata[p]
    if root.is_symlink() or root.resolve(strict=True)!=root:raise RuntimeError('Staging root must be the exact canonical directory')
    root_stat=root.stat();entries={};warnings=list(mount_errors)
    for p in sorted(root.iterdir()):
        s=p.lstat();entry={'name':p.name,'reasons':[],'bytes':0,'identity':[s.st_dev,s.st_ino,s.st_mtime_ns]}
        entries[p.name]=entry
        if p.is_symlink() or not stat.S_ISDIR(s.st_mode):entry['reasons'].append('not a regular staging directory');continue
        if s.st_dev!=root_stat.st_dev:entry['reasons'].append('different filesystem');continue
        temp=TEMP.fullmatch(p.name)
        if not SHA.fullmatch(p.name) and not temp:entry['reasons'].append('unknown staging name');continue
        entry['temporary']=bool(temp)
        if temp:
            if now-s.st_mtime<86400:entry['reasons'].append('temporary build younger than 24h')
            if (proc/temp[2]).exists():entry['reasons'].append('temporary build PID still exists')
            entry['completedAt']=s.st_mtime
        else:
            if not all((p/'website'/f).is_file() for f in REQUIRED):entry['reasons'].append('completion not established');continue
            entry['completedAt']=s.st_mtime
            marker=p/'.staging-complete.json'
            if marker.exists():
                try:
                    if marker.is_symlink():raise ValueError('symlink marker')
                    m=json.loads(marker.read_text())
                    if m['sha']!=p.name or m['version']!=1 or not isinstance(m['completedAt'],(int,float)) or not 0<m['completedAt']<=now:raise ValueError('invalid marker')
                    entry['completedAt']=m['completedAt']
                except (OSError,ValueError,KeyError,TypeError):
                    entry['reasons'].append('unrecognised completion marker');continue
            entry['completed']=True
    def protect(name,reason):
        if name in entries and reason not in entries[name]['reasons']:entries[name]['reasons'].append(reason)
    complete=sorted((e for e in entries.values() if e.get('completed')),key=lambda e:(e['completedAt'],e['name']),reverse=True)
    for e in complete[:6]:protect(e['name'],'six newest completed builds')
    for path,reason in [(ci/'pending-commit','pending publication'),(ci/'built-commit','latest completed build'),(state/'deployed','active production')]:
        try:
            value=path.read_text().strip()
            if not SHA.fullmatch(value):raise ValueError('invalid commit')
            protect(value,reason)
        except (OSError,ValueError):warnings.append('cannot establish '+reason+': '+str(path))
    references=[]
    try:
        current=(app/'current').resolve(strict=True)
        if current.parent!=(app/'releases').resolve():raise ValueError('active version outside releases')
        references.append((current,'active release'))
        previous=pathlib.Path((state/'previous-release').read_text().strip()).resolve(strict=True)
        if previous.parent!=(app/'releases').resolve():raise ValueError('rollback outside releases')
        references.append((previous,'previous working release'))
        for release in (app/'releases').iterdir():
            if release.is_dir():references.append((release.resolve(strict=True),'retained release'))
        for link in app.iterdir():
            if link.is_symlink():references.append((link.resolve(strict=True),'application release link'))
    except (OSError,ValueError,RuntimeError) as error:warnings.append('release/rollback inventory incomplete: '+str(error))
    try:
        paths,errors=process_paths(proc);warnings.extend(errors)
        references.extend((p,'active process') for p in paths)
    except OSError:warnings.append('process inventory incomplete')
    def owner(path):
        # resolve aliases and dependency links, including the old /home/dunedeploy path.
        try:resolved=path.resolve()
        except (OSError,RuntimeError):return None
        if root in resolved.parents:return resolved.relative_to(root).parts[0]
        return None
    scanned=set();queue=list(references)
    while queue:
        path,reason=queue.pop();name=owner(path)
        if name:protect(name,reason)
        release_name=path.name.removeprefix('ci-')
        if reason in ('active release','previous working release') and SHA.fullmatch(release_name):protect(release_name,reason)
        if reason=='retained release' and SHA.fullmatch(release_name):protect(release_name,reason)
        try:resolved=path.resolve(strict=True)
        except (OSError,RuntimeError):continue
        scan=resolved if resolved.is_dir() else resolved.parent
        if not (scan==root or root in scan.parents or scan==app/'releases' or app/'releases' in scan.parents):continue
        if scan==root:continue
        if name:scan=root/name
        if scan in scanned:continue
        scanned.add(scan)
        try:
            _,links,_=inspect(scan)
            for link in links:
                target=link.resolve(strict=True)
                if owner(target):queue.append((target,'dependency of '+str(scan)))
        except (OSError,RuntimeError):warnings.append('dependency inspection incomplete: '+str(scan))
    for e in entries.values():
        p=root/e['name']
        if not p.is_symlink() and p.is_dir():
            try:
                e['bytes'],_,devices=inspect(p)
                if devices-{root_stat.st_dev} or any(p==m or p in m.parents for m in mountpoints):protect(e['name'],'nested mount or filesystem')
            except OSError:protect(e['name'],'size/filesystem inspection incomplete')
    # A protected staging build may itself depend on another staging build.
    changed=True
    while changed:
        changed=False
        for e in list(entries.values()):
            if not e['reasons']:continue
            p=root/e['name']
            if p.is_symlink() or not p.is_dir():continue
            try:
                _,links,_=inspect(p)
                for link in links:
                    name=owner(link.resolve(strict=True))
                    if name and not entries[name]['reasons']:protect(name,'dependency of retained staging '+e['name']);changed=True
            except (OSError,RuntimeError):warnings.append('retained staging dependency inspection incomplete: '+e['name'])
    for guard in guards:
        try:
            s=pathlib.Path(guard['path']).lstat()
            if [s.st_dev,s.st_ino,s.st_mtime_ns]!=guard['identity']:warnings.append('publication state changed during inventory')
        except OSError:warnings.append('publication state unavailable')
    if warnings:
        for e in entries.values():protect(e['name'],'uncertain inventory; retained')
    candidates=[e for e in entries.values() if not e['reasons'] and (e.get('completed') or e.get('temporary'))]
    kept=[e for e in entries.values() if e not in candidates]
    return {'guards':guards,'root':str(root),'rootIdentity':[root_stat.st_dev,root_stat.st_ino],'candidates':candidates,'retained':kept,'estimatedBytes':sum(e['bytes'] for e in candidates),'warnings':sorted(set(warnings))}

def execute(*,apply=False,root=ROOT,ci=CI,app=APP,state=STATE,proc=pathlib.Path('/proc'),now=None):
    # Do expensive inventory/size work outside the mutex. Ordinary builds never run cleanup.
    with publication_lock(state) as acquired:
        if not acquired:return {'applied':False,'skipped':'publication/build lock is held','candidates':[],'retained':[],'estimatedBytes':0}
    report=plan(root,ci,app,state,proc,now);report['applied']=False;report['removed']=[]
    if not apply:return report
    if not shutil.rmtree.avoids_symlink_attacks:raise RuntimeError('Secure dir-fd deletion is unavailable')
    fd=os.open(root,os.O_RDONLY|os.O_DIRECTORY|os.O_NOFOLLOW)
    try:
        if list((os.fstat(fd).st_dev,os.fstat(fd).st_ino))!=report['rootIdentity']:raise RuntimeError('Staging root changed')
        for e in report['candidates']:
            name=e['name']
            # One directory per lock lease; builders/publication can run between deletions.
            with publication_lock(state) as acquired:
                if not acquired:
                    report['retained'].append({**e,'reasons':['publication/build lock is held; retained']});continue
                changed=False
                for guard in report['guards']:
                    try:
                        g=pathlib.Path(guard['path']).lstat()
                        if [g.st_dev,g.st_ino,g.st_mtime_ns]!=guard['identity']:changed=True
                    except OSError:changed=True
                paths,errors=process_paths(proc)
                for p in paths:
                    try:resolved=p.resolve()
                    except (OSError,RuntimeError):changed=True;continue
                    if root/name==resolved or root/name in resolved.parents:changed=True
                temp=TEMP.fullmatch(name)
                if temp and (proc/temp[2]).exists():changed=True
                try:
                    if any(root/name==m or root/name in m.parents for m in mounts(proc)):changed=True
                except (OSError,ValueError,IndexError):changed=True
                if changed or errors:
                    report['retained'].append({**e,'reasons':['state/process changed during cleanup; retained']});continue
                s=os.stat(name,dir_fd=fd,follow_symlinks=False)
                if not stat.S_ISDIR(s.st_mode) or [s.st_dev,s.st_ino,s.st_mtime_ns]!=e['identity']:raise RuntimeError('Unsafe or changed staging target')
                if root.lstat().st_ino!=report['rootIdentity'][1]:raise RuntimeError('Staging root replaced')
                shutil.rmtree(name,dir_fd=fd);report['removed'].append(name)
        report['applied']=True
    finally:os.close(fd)
    return report

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    mode=parser.add_mutually_exclusive_group()
    mode.add_argument('--apply',action='store_true',help='Delete only verified candidates; omitted means dry-run')
    mode.add_argument('--dry-run',action='store_true',help='Report candidates and preserve reasons without removing anything')
    args=parser.parse_args()
    print(json.dumps(execute(apply=args.apply),indent=2))
if __name__=='__main__':main()
