"""Publish canonical release chrome through existing stable nginx aliases."""
from pathlib import Path
import argparse
import json
import os
import subprocess

ASSETS = ('portal-navigation.js','portal-navigation.css','release.json',
          'menu-new-items.json','rates-and-charges.html','bank-rates.css')
DESTINATION = Path('/var/lib/dunerealms-public-rates')

def replace(path, data):
    temporary = path.with_name(path.name+'.publication-new')
    temporary.write_bytes(data)
    temporary.chmod(0o644)
    os.chown(temporary,0,0)
    os.replace(temporary,path)

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--apply',action='store_true')
    args=parser.parse_args()
    release=Path('/home/dunerealms/apps/dunerealms/current').resolve(strict=True)
    source=release/'dist/shared-chrome'
    data={name:(source/name).read_bytes() for name in ASSETS}
    metadata=json.loads(data['release.json'])
    if not args.apply:
        print(json.dumps({'plan':True,'version':metadata['version'],'assets':len(data)}));return
    if os.geteuid()!=0:raise RuntimeError('Deployment operator required')
    previous={name:(DESTINATION/name).read_bytes() for name in ASSETS}
    if previous == data:
        print(json.dumps({'applied':False,'unchanged':True,'version':metadata['version']}));return
    try:
        for name,content in data.items():replace(DESTINATION/name,content)
        # Check the actual nginx response, including its symlink policy. A file
        # readability check alone missed the previous 403 regression.
        for host in ('www','cp','forums','support','clans','wiki'):
            domain=host+'.dunerealms.com'
            prefix='dune-navigation' if host in ('forums','support') else 'portal-navigation'
            for filename,expected in ((prefix+'.css',data['portal-navigation.css']),
                                      (prefix+'.js',data['portal-navigation.js']),
                                      ('release.json',data['release.json'])):
                actual=subprocess.check_output(['curl','--noproxy','*','-fsS','--max-time','12',
                    '--resolve',domain+':443:127.0.0.1','https://'+domain+'/'+filename],stderr=subprocess.PIPE)
                if actual!=expected:raise RuntimeError('Shared publication mismatch: '+host+'/'+filename)
    except Exception:
        for name,content in previous.items():replace(DESTINATION/name,content)
        raise
    print(json.dumps({'applied':True,'version':metadata['version'],'hosts':6,'assets':len(data)}))

if __name__=='__main__':main()
