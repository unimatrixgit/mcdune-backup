import importlib.util,json,unittest
from pathlib import Path
spec=importlib.util.spec_from_file_location('voice',Path(__file__).with_name('install-user-voice-catalogue.py'));v=importlib.util.module_from_spec(spec);spec.loader.exec_module(v)
class VoiceCatalogue(unittest.TestCase):
 def test_only_new_player_nodes_are_added_and_existing_roles_retained(self):
  old={'version':1,'nodes':[{'node':'existing','highRisk':True}],'suggestedRoles':[{'id':'user','permissions':{'existing':True}}]};catalogue={'nodes':[{'node':n,'highRisk':False} for n in v.NODES]+[{'node':'voicechat.admin','highRisk':True}]};new=json.loads(v.extend(json.dumps(old),json.dumps(catalogue)));self.assertEqual(new['suggestedRoles'],old['suggestedRoles']);self.assertEqual(new['nodes'][0],old['nodes'][0]);self.assertEqual(len(new['nodes']),4);self.assertNotIn('voicechat.admin',[n['node'] for n in new['nodes']]);self.assertEqual(json.loads(v.extend(json.dumps(new),json.dumps(catalogue))),new)
 def test_existing_conflicting_node_is_refused(self):
  with self.assertRaises(ValueError):v.extend(json.dumps({'nodes':[{'node':'voicechat.listen','highRisk':True}]}),json.dumps({'nodes':[{'node':n,'highRisk':False} for n in v.NODES]}))
if __name__=='__main__':unittest.main()
