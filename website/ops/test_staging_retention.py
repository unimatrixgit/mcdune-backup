import fcntl
import importlib.util
import json
import os
import pathlib
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

spec=importlib.util.spec_from_file_location('retention',pathlib.Path(__file__).with_name('prune-staging-builds.py'))
retention=importlib.util.module_from_spec(spec)
spec.loader.exec_module(retention)

def sha(n):return f'{n:040x}'

class StagingRetentionTest(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory();self.addCleanup(self.tmp.cleanup)
        self.base=pathlib.Path(self.tmp.name)
        self.root=self.base/'ci/artifacts';self.root.mkdir(parents=True)
        self.ci=self.root.parent;self.state=self.base/'state';self.state.mkdir()
        (self.state/'safe-lock').touch()
        self.app=self.base/'app';(self.app/'releases').mkdir(parents=True)
        self.proc=self.base/'proc';(self.proc/'self').mkdir(parents=True)
        (self.proc/'self/mountinfo').write_text('')
        for n in range(1,19):self.build(n)
        self.release(1);self.release(2)
        (self.app/'current').symlink_to(self.app/'releases'/('ci-'+sha(1)))
        (self.state/'previous-release').write_text(str(self.app/'releases'/('ci-'+sha(2))))
        (self.state/'deployed').write_text(sha(1))
        (self.ci/'pending-commit').write_text(sha(18))
        (self.ci/'built-commit').write_text(sha(18))
        self.args=dict(root=self.root,ci=self.ci,app=self.app,state=self.state,proc=self.proc,now=200000)
    def build(self,n):
        p=self.root/sha(n)
        for f in retention.REQUIRED:
            file=p/'website'/f;file.parent.mkdir(parents=True,exist_ok=True);file.write_bytes(b'x'*4096)
        (p/'.staging-complete.json').write_text(json.dumps({'version':1,'sha':sha(n),'completedAt':n*100}))
        os.utime(p,(n*100,n*100));return p
    def release(self,n):
        p=self.app/'releases'/('ci-'+sha(n));p.mkdir();return p
    def process(self,pid,*,cwd=None,fd=None,mapped=None,arg=None):
        p=self.proc/str(pid);p.mkdir();(p/'fd').mkdir()
        if cwd:(p/'cwd').symlink_to(cwd)
        if fd:(p/'fd/3').symlink_to(fd)
        (p/'maps').write_text('1-2 r--p 0 00:00 0 '+str(mapped)+'\n' if mapped else '')
        (p/'cmdline').write_bytes(str(arg).encode()+b'\0' if arg else b'')
    def run_cleanup(self,apply=False):return retention.execute(apply=apply,**self.args)
    def test_six_newest_plus_old_active_rollback_processes_pending_and_transitive_dependencies(self):
        self.process(123,cwd=self.root/sha(3),fd=self.root/sha(9)/'website/package.json',mapped=self.root/sha(10)/'website/package.json',arg=self.root/sha(11)/'website/package.json')
        (self.ci/'pending-commit').write_text(sha(4))
        release=self.release(5);(release/'node_modules').symlink_to(self.root/sha(6))
        (self.root/sha(6)/'dependency').symlink_to(self.root/sha(7))
        outside=self.base/'uploads';outside.mkdir();(outside/'keep').write_text('untouched')
        (self.root/sha(8)/'external').symlink_to(outside)
        dry=self.run_cleanup();self.assertFalse(dry['warnings'])
        self.assertEqual({e['name'] for e in dry['candidates']},{sha(8),sha(12)})
        self.assertGreater(dry['estimatedBytes'],0);self.assertEqual(len(list(self.root.iterdir())),18)
        result=self.run_cleanup(True);self.assertEqual(set(result['removed']),{sha(8),sha(12)})
        for n in [1,2,3,4,5,6,7,9,10,11,13,14,15,16,17,18]:self.assertTrue((self.root/sha(n)).is_dir())
        self.assertEqual((outside/'keep').read_text(),'untouched')
    def test_live_build_and_publication_locks_skip_without_waiting_or_removing(self):
        for mode in (fcntl.LOCK_EX,fcntl.LOCK_SH):
            with (self.state/'safe-lock').open() as lock:
                fcntl.flock(lock,mode)
                result=self.run_cleanup(True);self.assertIn('lock',result['skipped'])
                self.assertEqual(len(list(self.root.iterdir())),18)
    def test_concurrent_publication_process_prevents_cleanup(self):
        program="import fcntl,sys; f=open(sys.argv[1]); fcntl.flock(f,fcntl.LOCK_EX); print('locked',flush=True); sys.stdin.read()"
        child=subprocess.Popen([sys.executable,'-c',program,str(self.state/'safe-lock')],stdin=subprocess.PIPE,stdout=subprocess.PIPE,text=True)
        try:
            self.assertEqual(child.stdout.readline().strip(),'locked')
            result=self.run_cleanup(True);self.assertIn('lock',result['skipped'])
            self.assertEqual(len(list(self.root.iterdir())),18)
        finally:child.communicate('',timeout=5)
    def test_temporary_directories_need_old_age_missing_pid_and_no_process_reference(self):
        old=self.root/('.'+sha(30)+'.tmp.99999');old.mkdir();(old/'test').write_text('old');os.utime(old,(1,1))
        active=self.root/('.'+sha(31)+'.tmp.123');active.mkdir();os.utime(active,(1,1));self.process(123,cwd=active)
        recent=self.root/('.'+sha(32)+'.tmp.777');recent.mkdir();os.utime(recent,(199999,199999))
        result=self.run_cleanup(True);self.assertIn(old.name,result['removed']);self.assertTrue(active.exists());self.assertTrue(recent.exists())
    def test_unknown_incomplete_symlink_and_invalid_marker_are_retained(self):
        outside=self.base/'database';outside.mkdir();(outside/'keep').write_text('data')
        alias=self.root/sha(20);alias.symlink_to(outside)
        unknown=self.root/'not-a-build';unknown.mkdir()
        incomplete=self.root/sha(21);incomplete.mkdir()
        (self.root/sha(3)/'.staging-complete.json').write_text('{}')
        result=self.run_cleanup(True)
        for p in [alias,unknown,incomplete,self.root/sha(3)]:self.assertTrue(p.exists())
        self.assertEqual((outside/'keep').read_text(),'data')
    def test_unreadable_process_inventory_fails_closed(self):
        with patch.object(retention,'process_paths',return_value=([],['permission denied'])):
            result=self.run_cleanup(True)
        self.assertEqual(result['removed'],[]);self.assertEqual(len(result['retained']),18)
    def test_missing_rollback_fails_closed_and_reports(self):
        (self.state/'previous-release').unlink()
        result=self.run_cleanup(True);self.assertEqual(result['removed'],[]);self.assertTrue(result['warnings'])
    def test_broken_additional_rollback_alias_is_reported_and_every_build_retained(self):
        (self.app/'rollback-bank-v1').symlink_to(self.app/'releases/removed-version')
        result=self.run_cleanup(True)
        self.assertEqual(result['removed'],[]);self.assertEqual(len(result['retained']),18)
        self.assertIn('removed-version',' '.join(result['warnings']))
    def test_state_change_after_inventory_prevents_deletion(self):
        original=retention.plan
        def changed(*args,**kwargs):
            result=original(*args,**kwargs);(self.ci/'pending-commit').write_text(sha(3));return result
        with patch.object(retention,'plan',side_effect=changed):result=self.run_cleanup(True)
        self.assertEqual(result['removed'],[])
    def test_mount_inside_candidate_is_never_traversed_or_deleted(self):
        mount=self.root/sha(3)/'mounted';mount.mkdir()
        (self.proc/'self/mountinfo').write_text('1 0 8:1 / '+str(mount)+' rw - ext4 /dev/test rw\n')
        visited=[];scandir=os.scandir
        def observe(path):
            visited.append(str(path));return scandir(path)
        with patch.object(retention.os,'scandir',side_effect=observe):result=self.run_cleanup(True)
        self.assertNotIn(str(mount),visited)
        self.assertNotIn(sha(3),result['removed']);self.assertTrue(mount.exists())
    def test_builder_does_not_wait_on_cleanup_and_retries_only_the_busy_code(self):
        with (self.state/'safe-lock').open() as lock:
            fcntl.flock(lock,fcntl.LOCK_EX)
            command='exec 9< "$1"; flock --shared --nonblock 9 || exit 75'
            result=subprocess.run(['bash','-c',command,'lock-test',str(self.state/'safe-lock')],timeout=2)
            self.assertEqual(result.returncode,75)
        retry=pathlib.Path(__file__).with_name('dunerealms-staging-build-lock.conf').read_text()
        self.assertIn('RestartForceExitStatus=75',retry)
    def test_completion_marker_orders_finished_builds_instead_of_later_file_edits(self):
        (self.root/sha(12)/'.staging-complete.json').write_text(json.dumps({'version':1,'sha':sha(12),'completedAt':199999}))
        result=self.run_cleanup()
        newest=[e['name'] for e in result['retained'] if 'six newest completed builds' in e['reasons']]
        self.assertEqual(set(newest),{sha(n) for n in [12,14,15,16,17,18]})
    def test_symbolic_staging_root_is_rejected(self):
        alias=self.base/'alias';alias.symlink_to(self.root)
        with self.assertRaises(RuntimeError):retention.execute(root=alias,**{k:v for k,v in self.args.items() if k!='root'})
    def test_integration_uses_existing_async_task_and_same_lock_for_writers(self):
        ops=pathlib.Path(__file__).parent
        for name in ['dunerealms-build-release','dunerealms-ci-trigger']:
            source=(ops/name).read_text();self.assertIn(str(retention.STATE/'safe-lock'),source);self.assertIn('flock --shared',source)
            self.assertNotIn('prune-staging',source)
        config=(ops/'dunerealms-staging-retention.conf').read_text()
        self.assertIn('dunerealms-prune-web-releases.service',config);self.assertNotIn('dunerealms-ci-promote.service',config)

if __name__=='__main__':unittest.main()
