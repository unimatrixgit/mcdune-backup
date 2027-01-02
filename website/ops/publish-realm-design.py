"""Publish only shared native presentation assets from an active reviewed release."""
import argparse,pathlib,subprocess,json,hashlib,re,os,shutil,urllib.parse
p=argparse.ArgumentParser();p.add_argument('--expected-release',required=True);p.add_argument('--apply',action='store_true');p.add_argument('--plan-hash');args=p.parse_args()
assert re.fullmatch(r'[a-f0-9]{40}',args.expected_release)
release=pathlib.Path('/home/dunerealms/apps/dunerealms/current').resolve(strict=True)
assert release.name=='ci-'+args.expected_release
base=pathlib.Path('/home/dunerealms/apps/integrations').resolve(strict=True)
node='/home/dunerealms/.nvm/versions/node/v22.23.3/bin/node'
result=subprocess.run([node,'--input-type=module','-e',"import {SHARED_HEADER,SHARED_HEAD} from './scripts/portal-navigation.mjs';import {sharedHomepageHeaderScript} from './scripts/homepage-header.mjs';import {SHARED_FOOTER,sharedFooterBrandScript} from './scripts/site-chrome.mjs';console.log(JSON.stringify({header:SHARED_HEADER,head:SHARED_HEAD,footer:SHARED_FOOTER,runtime:sharedHomepageHeaderScript()+sharedFooterBrandScript()}));"],cwd=release,capture_output=True,text=True,check=True)
chrome=json.loads(result.stdout);script=(release/'web/realm-design.js').read_text()+chrome['runtime'];support_css=(release/'scripts/osticket-presentation.css').read_text();forum_css=(release/'scripts/mybb-presentation.css').read_text();css=(release/'web/realm-design.css').read_text()+'\n'+(release/'scripts/homepage-header.css').read_text()+'\n'+support_css+'\n'+forum_css+'\n'+(release/'scripts/shared-footer.css').read_text();assert '__duneRealmDesign' in script and 'dr-native' in css and 'data-shared-header-source="homepage"' in chrome['header']
start='/* DUNE REALM DESIGN START */';end='/* DUNE REALM DESIGN END */'
def append(old,content):
 if start in old:
  assert old.count(start)==old.count(end)==1
  old=old[:old.index(start)]+old[old.index(end)+len(end):]
 return old.rstrip()+'\n'+start+'\n'+content+'\n'+end+'\n'
native_head=chrome['head'].replace('href="/portal-navigation.css"','href="https://www.dunerealms.com/portal-navigation.css"').replace('src="/portal-navigation.js"','src="https://www.dunerealms.com/portal-navigation.js"')
# Native services execute the compiled same-origin navigation script, which
# already includes realm-design.js. Keep their existing script security policy.
native_head=re.sub(r'<script\b[^>]*src="[^"]*/realm-design\.js[^>]*></script>','',native_head)
changes={'shared-header.html':chrome['header'],'shared-header-head.html':native_head,'shared-footer.html':chrome['footer']}
hook=base/'shared-header.php';original_hook=hook.read_text();assert any(v in original_hook for v in ('v=canonical-362','v=realm-design-1','v=template-fix-6000'))
original_hook='\n'.join(line for line in original_hook.split('\n') if 'shared-memorial.html' not in line)
changes['shared-header.php']=original_hook.replace('v=canonical-362','v=template-fix-6000').replace('v=realm-design-1','v=template-fix-6000').replace('dune-osticket-theme.css?v=20261103-alpha','dune-osticket-theme.css?v=template-fix-6000').replace('dune-forum-polish.css?v=328-1','dune-forum-polish.css?v=template-fix-6000')
for app in ['mybb','osticket']:
 for ext,content in [('js',(release/'dist/shared-chrome/portal-navigation.js').read_text()),('css',(release/'dist/shared-chrome/portal-navigation.css').read_text()+'\n'+re.sub(r'^@import[^;]+;\s*','',css))]:
  relative=app+'/dune-navigation.'+ext;target=(base/relative).resolve(strict=True);assert target.is_relative_to(base)
  changes[relative]=content
support_theme=(base/'osticket/dune-osticket-theme.css').resolve(strict=True);assert support_theme.is_relative_to(base)
changes['osticket/dune-osticket-theme.css']=append(support_theme.read_text(),support_css)
forum_theme=(base/'mybb/dune-forum-polish.css').resolve(strict=True);assert forum_theme.is_relative_to(base)
changes['mybb/dune-forum-polish.css']=append(forum_theme.read_text(),forum_css)
changes['mybb/inc/plugins/dune_sections.php']=(release/'integrations/mybb/inc/plugins/dune_sections.php').read_text()
targets={name:(base/name).resolve(strict=True) for name in changes}
assert all(target.is_relative_to(base) for target in targets.values())
# The standalone shop host keeps its own document and iframe bridge.
shop_root=pathlib.Path('/var/www/dunerealms-shop-portal').resolve(strict=True)
shop_html=(release/'web/shop.html').read_text()
shop_html=re.sub(r'(<iframe\b[^>]*\bsrc=")[^"]+',r'\1https://shop.dunerealms.com/catalog/dune-shop?currency=EUR',shop_html,count=1)
shop_html=shop_html.replace('src="/shop-embed.js"','src="https://shop.dunerealms.com/oscommerce-embed.js"')
def absolute(match):
 value=match.group(2)
 if value.startswith(('#','data:','mailto:','tel:','javascript:')):return match.group(0)
 return match.group(1)+'="'+urllib.parse.urljoin('https://www.dunerealms.com/shop.html',value)+'"'
shop_html=re.sub(r'\b(src|href)="([^"]*)"',absolute,shop_html)
changes['shop-portal/index.html']=shop_html;targets['shop-portal/index.html']=(shop_root/'index.html').resolve(strict=True)
assert targets['shop-portal/index.html'].is_relative_to(shop_root)
shop_app=pathlib.Path('/home/dunerealms/apps/oscommerce').resolve(strict=True)
shop_inner=(shop_app/'oscommerce-inner.js').resolve(strict=True);assert shop_inner.is_relative_to(shop_app)
# Keep the native resizing/checkout bridge and apply the same design inside it.
changes['shop-native/oscommerce-inner.js']=append(shop_inner.read_text(),script)
targets['shop-native/oscommerce-inner.js']=shop_inner
account=(shop_app/'lib/frontend/components/DuneAccount.php').resolve(strict=True);assert account.is_relative_to(shop_app)
original_account=account.read_text();source_account=(release/'ops/oscommerce/DuneAccount.php').read_text()
bootstrap_pattern=r'    // DUNE SHOP DESIGN BOOTSTRAP START[\s\S]*?    // DUNE SHOP DESIGN BOOTSTRAP END'
bootstrap=re.search(bootstrap_pattern,source_account).group(0)
if 'DUNE SHOP DESIGN BOOTSTRAP START' in original_account:
 assert len(re.findall(bootstrap_pattern,original_account))==1
 account_content=re.sub(bootstrap_pattern,lambda _:bootstrap,original_account,count=1)
else:
 old_bootstrap='    public function bootstrap($app):void { $app->on(\\yii\\base\\Application::EVENT_BEFORE_REQUEST,fn()=>self::handle($app)); }'
 assert original_account.count(old_bootstrap)==1
 account_content=original_account.replace(old_bootstrap,bootstrap,1)
 assert account_content.replace(bootstrap,old_bootstrap,1)==original_account
changes['shop-native/DuneAccount.php']=account_content;targets['shop-native/DuneAccount.php']=account
for kind,document in [('clans','clan-center-index.html'),('corp','company-center-index.html')]:
 root=pathlib.Path('/var/www/dunerealms-'+kind).resolve(strict=True)
 name=kind+'-portal/index.html';changes[name]=(release/'ops'/document).read_text();targets[name]=(root/'index.html').resolve(strict=True)
 assert targets[name].is_relative_to(root)
forge=pathlib.Path('/home/dunerealms/apps/forgejo/custom/templates/custom').resolve(strict=True)
for document in ['header.tmpl','body_outer_pre.tmpl']:
 target=(forge/document).resolve(strict=True);assert target.is_relative_to(forge)
 old=target.read_text();assert '{{' not in old
 if document=='header.tmpl':
  content=re.sub(r'<(?:link|script)\b[^>]*(?:portal-navigation|realm-design)[^>]*>(?:</script>)?','',old)
  content=chrome['head']+'\n'+content
 else:
  assert old.count('<header')==1
  content=re.sub(r'<header\b[^>]*>[\s\S]*?</header>',chrome['header'],old,count=1)
 name='forge-templates/'+document;changes[name]=content;targets[name]=target
plan=[]
for relative,content in changes.items():
 target=targets[relative]
 plan.append({'path':relative,'old':hashlib.sha256(target.read_bytes()).hexdigest(),'new':hashlib.sha256(content.encode()).hexdigest()})
digest=hashlib.sha256(json.dumps(plan,sort_keys=True,separators=(',',':')).encode()).hexdigest()
print(json.dumps({'release':args.expected_release,'files':len(plan),'planHash':digest,'presentationOnly':True,'businessRecordsChanged':False,'applied':False}))
if args.apply:
 assert os.getuid()==0 and args.plan_hash==digest
 backup=pathlib.Path('/home/dunerealms/backups/realm-design-'+args.expected_release);backup.mkdir(mode=0o700,parents=True,exist_ok=True)
 for entry in plan:
  target=targets[entry['path']];assert hashlib.sha256(target.read_bytes()).hexdigest()==entry['old']
  saved=backup/entry['path'];saved.parent.mkdir(mode=0o700,parents=True,exist_ok=True)
  if not saved.exists():shutil.copy2(target,saved)
  temporary=target.with_name(target.name+'.realm-design-new');temporary.write_text(changes[entry['path']]);os.chmod(temporary,target.stat().st_mode & 0o777);os.chown(temporary,target.stat().st_uid,target.stat().st_gid)
  if target.suffix=='.php':subprocess.run(['php','-l',str(temporary)],check=True,capture_output=True)
  os.replace(temporary,target)
 print(json.dumps({'applied':True,'files':len(plan),'planHash':digest,'businessRecordsChanged':False,'backup':str(backup)}))
