from pathlib import Path
import re,subprocess,urllib.request,urllib.parse
app=Path('/home/dunerealms/apps/oscommerce');target=Path('/var/www/dunerealms-shop-portal');target.mkdir(exist_ok=True)
html=urllib.request.urlopen('https://www.dunerealms.com/shop.html',timeout=30).read().decode()
html=re.sub(r'(<iframe\b[^>]*\bsrc=")[^"]+',r'\1https://shop.dunerealms.com/catalog/dune-shop?currency=EUR',html,count=1)
html=html.replace('src="/shop-embed.js"','src="https://shop.dunerealms.com/oscommerce-embed.js"')
def absolute(m):
 attr,value=m.group(1),m.group(2)
 if value.startswith(('#','data:','mailto:','tel:','javascript:')):return m.group(0)
 if not re.match(r'^https?://',value):value=urllib.parse.urljoin('https://www.dunerealms.com/shop.html',value)
 return attr+'="'+value+'"'
html=re.sub(r'\b(src|href)="([^"]*)"',absolute,html)
(target/'index.html').write_text(html)
layout=app/'lib/frontend/themes/basic/layouts/main.tpl'
original=subprocess.check_output(['runuser','-u','dunerealms','--','git','-C',str(app),'show','HEAD:lib/frontend/themes/basic/layouts/main.tpl'],text=True)
original=original.replace('<title>{$this->title}</title>','<title>DuneRealms Shop</title>')
layout.write_text(original.replace('</head>','<link rel="stylesheet" href="/dune-oscommerce.css?v=3"><link rel="stylesheet" href="/dune-shop-cards.css?v=1"><script src="/oscommerce-inner.js" defer></script>\n</head>'))
sql="""UPDATE dunerealms_oscommerce.platforms SET is_default=0,status=0 WHERE platform_id IN (1,7,8,9,10);
UPDATE dunerealms_oscommerce.platforms SET is_default=1,status=1,platform_name='DuneRealms Shop',platform_owner='DuneRealms',platform_url='shop.dunerealms.com/catalog',platform_url_secure='shop.dunerealms.com/catalog',ssl_enabled=2 WHERE platform_id=7;
UPDATE dunerealms_oscommerce.configuration SET configuration_value='DuneRealms Shop' WHERE configuration_key='STORE_NAME';
"""
subprocess.run(['mysql'],input=sql,text=True,check=True,capture_output=True)
subprocess.run(['chown','dunerealms:dunerealms',str(layout)],check=True)
print('Published independent portal with central header/footer and osCommerce iframe; original shop page unchanged')
