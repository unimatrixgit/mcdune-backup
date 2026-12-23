import json
from pathlib import Path
import sys
import unittest
sys.path.insert(0,str(Path(__file__).resolve().parent))
import test_plugin_fleet_install as fixtures
Service=fixtures.Service
SOURCE=fixtures.SOURCE
installer=fixtures.installer
from plugin_fleet_rollback import rollback_receipt,metadata

class ReceiptRollbackTests(unittest.TestCase):
 def setUp(self):
  self.fixture=fixtures.FleetInstallerTests();self.fixture.setUp();self.addCleanup(self.fixture.temp.cleanup)
  self.service=Service();self.receipt=Path(installer.apply(self.fixture.deployment(),self.fixture.base/'backups',self.service)[0]);self.service.calls.clear()
 def test_readiness_failure_rollback_restores_original_names_hashes_owners_and_mode(self):
  old=json.loads(self.receipt.read_text())['server']['previous'][0]
  before=(self.fixture.root/'server.properties').read_bytes()
  self.assertFalse(rollback_receipt(self.receipt,SOURCE)['applied']);self.assertEqual(self.service.calls,[])
  result=rollback_receipt(self.receipt,SOURCE,True,self.service)
  self.assertTrue(result['applied']);self.assertTrue((self.fixture.plugins/'legacy-gui.jar').exists());self.assertFalse((self.fixture.plugins/'DunerealmsGUI.jar').exists())
  self.assertEqual(installer.digest(self.fixture.plugins/'legacy-gui.jar'),old['sha256']);self.assertEqual(metadata(self.fixture.plugins/'legacy-gui.jar'),old['metadata'])
  self.assertEqual((self.fixture.root/'server.properties').read_bytes(),before)
  calls=len(self.service.calls);self.assertTrue(rollback_receipt(self.receipt,SOURCE,True,self.service)['alreadyRestored']);self.assertEqual(calls,len(self.service.calls))
 def test_corrupt_backup_and_later_plugin_drift_stop_before_service_actions(self):
  (self.receipt.parent/'legacy-gui.jar').write_bytes(b'corrupt')
  with self.assertRaises(ValueError):rollback_receipt(self.receipt,SOURCE,True,self.service)
  self.assertEqual(self.service.calls,[])
 def test_unexpected_candidate_bytes_are_not_destroyed(self):
  (self.fixture.plugins/'DunerealmsGUI.jar').write_bytes(b'later owner change')
  with self.assertRaises(ValueError):rollback_receipt(self.receipt,SOURCE,True,self.service)
  self.assertEqual(self.service.calls,[])
 def test_legacy_receipt_requires_explicit_owner_and_original_state(self):
  data=json.loads(self.receipt.read_text());data.pop('formatVersion');data.pop('wasActive')
  for row in data['server']['previous']:row.pop('metadata')
  self.receipt.write_text(json.dumps(data));owner=metadata(self.fixture.plugins)
  with self.assertRaises(ValueError):rollback_receipt(self.receipt,SOURCE,True,self.service)
  with self.assertRaises(ValueError):rollback_receipt(self.receipt,SOURCE,True,self.service,legacy_was_active=True)
  result=rollback_receipt(self.receipt,SOURCE,True,self.service,legacy_owner=(owner['uid'],owner['gid']),legacy_was_active=True)
  self.assertTrue(result['applied']);self.assertTrue(self.service.active)
 def test_wrong_source_is_refused_without_stopping(self):
  with self.assertRaises(ValueError):rollback_receipt(self.receipt,'b'*40,True,self.service)
  self.assertEqual(self.service.calls,[])
 def test_application_readiness_rollback_restores_config_bytes_and_metadata(self):
  relative='MCGUI/config.yml';target=self.fixture.plugins/relative;target.parent.mkdir()
  original=b'# previous managed configuration\ntelemetry: false\n';candidate=b'# candidate\n'
  target.write_bytes(original);owner=metadata(target)
  saved=self.receipt.parent/'configurations'/relative;saved.parent.mkdir(parents=True);saved.write_bytes(original)
  target.write_bytes(candidate)
  data=json.loads(self.receipt.read_text());data['server']['configurations']=[{'path':relative,'sha256':installer.digest(target),'previousSha256':installer.digest(saved),'previousMetadata':owner}]
  self.receipt.write_text(json.dumps(data))
  rollback_receipt(self.receipt,SOURCE,True,self.service)
  self.assertEqual(target.read_bytes(),original);self.assertEqual(metadata(target),owner)

if __name__=='__main__':unittest.main()
