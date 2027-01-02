import importlib.util
import pathlib
import tempfile
import unittest


spec = importlib.util.spec_from_file_location(
    "promoter", pathlib.Path(__file__).with_name("promote-safe-v3.py")
)
promoter = importlib.util.module_from_spec(spec)
spec.loader.exec_module(promoter)


class ServingPortsTest(unittest.TestCase):
    def test_combined_virtual_hosts_select_web_and_panel_separately(self):
        with tempfile.TemporaryDirectory() as directory:
            config = pathlib.Path(directory) / "combined.conf"
            config.write_text(
                "proxy_pass http://127.0.0.1:3200;\n"
                "proxy_pass http://127.0.0.1:3203;\n"
                "proxy_pass http://127.0.0.1:3200/api/worlds;\n"
            )
            self.assertEqual(promoter.config_port(config), 3200)
            self.assertEqual(promoter.config_port(config, "cp"), 3203)

    def test_ambiguous_live_web_ports_refuse_promotion(self):
        with tempfile.TemporaryDirectory() as directory:
            config = pathlib.Path(directory) / "combined.conf"
            config.write_text(
                "proxy_pass http://127.0.0.1:3100;\n"
                "proxy_pass http://127.0.0.1:3200;\n"
            )
            with self.assertRaises(RuntimeError):
                promoter.config_port(config)


if __name__ == "__main__":
    unittest.main()
