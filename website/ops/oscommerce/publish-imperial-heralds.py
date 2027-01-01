#!/usr/bin/env python3
"""Publish only the reviewed osCommerce controller/styles; never change shop SQL."""
import argparse, hashlib, os, pathlib, subprocess
parser=argparse.ArgumentParser();parser.add_argument('--apply',action='store_true');args=parser.parse_args()
if os.geteuid()!=0: raise SystemExit('Root operator required')
app=pathlib.Path('/home/dunerealms/apps/oscommerce').resolve(strict=True)
source=pathlib.Path(__file__).resolve().parent
specs=[('DuneShopController.php','lib/frontend/controllers/DuneShopController.php','c977e5d9383d99c1a75caa15c2e769b1f54966114baa91ab54de45bcc05b752f','e7280af87f7dbd4043f405bd64e991944a8842db6aa12ef1c0ff391f91c78b23'),('dune-shop-cards.css','dune-shop-cards.css','03f8f72ead3b514bd5c426d43ae87757b3c7460d94dd4e78a6bc99f555dd69eb','370bc3649f012df5917249ee550d1a751ff9234e468ec803d1f5217fed69f593')]
def canonical(path):return path.read_bytes().replace(bytes([13,10]),bytes([10]))
def digest(data):return hashlib.sha256(data).hexdigest()
plan=[]
for name,relative,before,after in specs:
    target=(app/relative).resolve(strict=True)
    if not target.is_relative_to(app):raise SystemExit('Target escaped the shop root')
    body=canonical(source/name)
    if digest(body)!=after:raise SystemExit('Unreviewed source: '+name)
    current=digest(canonical(target))
    if current not in (before,after):raise SystemExit('Live file changed; preserve and review: '+relative)
    plan.append((name,target,body,current!=after))
subprocess.run(['php','-l',str(source/'DuneShopController.php')],check=True)
for name,target,body,changed in plan:
    if args.apply and changed:
        stat=target.stat();temporary=target.with_name('.'+target.name+'.heralds-'+str(os.getpid()))
        try:
            with temporary.open('xb') as handle:handle.write(body)
            temporary.chmod(stat.st_mode & 0o777);os.chown(temporary,stat.st_uid,stat.st_gid);os.replace(temporary,target)
        finally:
            if temporary.exists():temporary.unlink()
    print(('APPLIED' if args.apply and changed else 'UNCHANGED' if not changed else 'READY')+' '+name)
