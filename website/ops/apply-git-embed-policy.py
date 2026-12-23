#!/usr/bin/env python3
"""Apply the CP-only DuneGit embedding policy to the current website upstream."""
from pathlib import Path
import datetime,fcntl,re,shutil,subprocess
lock=open('/var/lib/dunerealms-ci-promote/safe-lock','a')
fcntl.flock(lock,fcntl.LOCK_EX)
p=Path('/etc/nginx/sites-enabled/dunerealms.com.conf')
s=p.read_text()
marker='  # DuneGit embedded workspace policy'
if marker in s:
 print('DuneGit embedding policy already installed.')
 raise SystemExit(0)
assert s.count('  location / {')==1
port=re.search(r'proxy_pass\s+http://127\.0\.0\.1:(\d+)/;',s).group(1)
block='''  # DuneGit embedded workspace policy
  location ^~ /git/ {
    proxy_pass http://127.0.0.1:PORT;
    proxy_http_version 1.1;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-Host $host;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_hide_header X-Frame-Options;
    add_header Content-Security-Policy "frame-ancestors 'self' https://cp.dunerealms.com" always;
    add_header X-Content-Type-Options nosniff always;
    add_header Referrer-Policy strict-origin-when-cross-origin always;
    add_header Strict-Transport-Security "max-age=15552000" always;
    proxy_read_timeout 300s;
    proxy_send_timeout 300s;
  }
'''.replace('PORT',port)
folder=Path('/var/lib/dunerealms-maintenance/git-embed-'+datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%SZ'))
folder.mkdir(mode=0o700)
backup=folder/'dunerealms.com.conf';shutil.copy2(p,backup)
p.write_text(s.replace('  location / {',block+'  location / {',1))
try:
 subprocess.run(['nginx','-t'],check=True,capture_output=True)
 subprocess.run(['nginx','-s','reload'],check=True,capture_output=True)
except Exception:
 shutil.copy2(backup,p);subprocess.run(['nginx','-t'],check=True,capture_output=True);subprocess.run(['nginx','-s','reload'],check=True,capture_output=True)
 raise
print('Installed DuneGit CP embedding policy; rollback:',backup)
