import hashlib
import io
import unittest
import zipfile
from stage_multiverse_core import verify

class VendorIdentity(unittest.TestCase):
    def fixture(self, name="Multiverse-Core"):
        out=io.BytesIO()
        with zipfile.ZipFile(out,"w") as z:
            z.writestr("plugin.yml",f"name: {name}\nversion: 5.8.2\n")
        data=out.getvalue()
        pin={k:hashlib.new(k,data).hexdigest() for k in ["sha256","sha512"]}
        return data,dict(pin,version="5.8.2",scope=["lobby"],optionalModulesInstalled=[])

    def test_exact_identity(self):
        data,pin=self.fixture();verify(data,pin)

    def test_changed_binary_rejected(self):
        data,pin=self.fixture()
        with self.assertRaises(ValueError):verify(data+b"changed",pin)

    def test_inventory_module_rejected(self):
        data,pin=self.fixture("Multiverse-Inventories")
        with self.assertRaises(ValueError):verify(data,pin)

    def test_scope_and_optional_modules_rejected(self):
        data,pin=self.fixture()
        for edit in [dict(scope=["sigma_draconis_iv"]),dict(optionalModulesInstalled=["inventories"])]:
            with self.assertRaises(ValueError):verify(data,dict(pin,**edit))

if __name__=="__main__":unittest.main()
