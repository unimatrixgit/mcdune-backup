import struct,tempfile,unittest
from pathlib import Path
from arrakis_tabr_regions import records,write

class RegionPreservationTest(unittest.TestCase):
 def test_selected_payload_and_timestamp_unchanged_unselected_absent(self):
  with tempfile.TemporaryDirectory()as temporary:
   root=Path(temporary);before=root/'r.1.2.mca';after=root/'output';after.mkdir()
   def row(payload,stamp):return {'record':struct.pack('>I',len(payload)+1)+b'\2'+payload,'timestamp':struct.pack('>I',stamp)}
   wanted={(46,88):row(b'selected native compressed payload',582341)}
   write(before,{**wanted,(47,88):row(b'outside selected area',123)})
   actual,external=records(before,set(wanted));self.assertEqual(wanted,actual);self.assertEqual({},external)
   write(after/before.name,actual)
   actual,_=records(after/before.name,{(46,88),(47,88)});self.assertEqual(wanted,actual)
   self.assertNotIn(b'outside selected area',(after/before.name).read_bytes())
 def test_invalid_selected_allocation_refused(self):
  with tempfile.TemporaryDirectory()as temporary:
   path=Path(temporary)/'r.0.0.mca';data=bytearray(8192);data[:4]=b'\0\0\1\1';path.write_bytes(data)
   with self.assertRaises(ValueError):records(path,{(0,0)})
 def test_existing_destination_never_overwritten(self):
  with tempfile.TemporaryDirectory()as temporary:
   path=Path(temporary)/'r.0.0.mca';path.write_bytes(b'protected')
   with self.assertRaises(ValueError):write(path,{})
   self.assertEqual(b'protected',path.read_bytes())
 def test_external_chunk_requires_and_preserves_exact_payload(self):
  with tempfile.TemporaryDirectory()as temporary:
   path=Path(temporary)/'r.0.0.mca';row={'record':struct.pack('>I',1)+b'\x82','timestamp':b'\0\0\0\1'}
   write(path,{(0,0):row})
   with self.assertRaises(ValueError):records(path,{(0,0)})
   (path.parent/'c.0.0.mcc').write_bytes(b'external native compressed bytes')
   actual,external=records(path,{(0,0)})
   self.assertEqual({(0,0):row},actual);self.assertEqual({'c.0.0.mcc':b'external native compressed bytes'},external)
 def test_native_unpadded_last_sector_is_supported_without_changing_payload(self):
  with tempfile.TemporaryDirectory()as temporary:
   path=Path(temporary)/'r.0.0.mca';row={'record':struct.pack('>I',5)+b'\2data','timestamp':b'\0\0\0\1'}
   write(path,{(0,0):row});path.write_bytes(path.read_bytes()[:8192+len(row['record'])])
   actual,_=records(path,{(0,0)});self.assertEqual({(0,0):row},actual)
if __name__=='__main__':unittest.main()
