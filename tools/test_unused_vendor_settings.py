import re
import runpy
import unittest
from pathlib import Path


MODULE = runpy.run_path(str(Path(__file__).with_name('disable-unused-vendor-settings.py')))
patch = MODULE['patch']


class UnusedVendorSettingsTest(unittest.TestCase):
    def test_preserves_quotes_comments_line_endings_and_unrelated_settings(self):
        source = (b'plugin:\r\n  update_notifications:\r\n    alerts: "true" # vendor\r\n'
                  b'    major_only: true\r\nother:\r\n  alerts: true')
        targets = {'plugin.update_notifications.alerts'}
        self.assertEqual(patch(source, targets), source.replace(b'"true"', b'"false"'))

    def test_nested_paths_and_already_disabled_values(self):
        source = (b'addons:\n  suggestions: true\ndynmap:\n  enableDynmapIntegration: true\n'
                  b'update-check:\n  enabled: true\nusage-reporting:\n  enabled: false\n'
                  b'dpc-api:\n  login-reminder: true\n')
        targets = MODULE['SETTINGS']['MedievalFactions'][1]
        after = patch(source, targets)
        self.assertEqual(after, source.replace(b': true', b': false', 3))
        self.assertEqual(patch(after, targets), after)

    def test_refuses_missing_invalid_and_duplicate_target(self):
        for data in (b'a: true', b'b: yes', b'b: true\nb: false'):
            with self.subTest(data=data), self.assertRaises(ValueError):
                patch(data, {'b'})

    def test_pins_cover_only_six_servers_and_exact_vendors(self):
        pins = MODULE['PINS']
        self.assertEqual(set(pins), {'lobby', 'arrakis', 'caladan', 'giedi_prime',
                                     'kaitain', 'sigma_draconis_iv'})
        for vendors in pins.values():
            self.assertEqual(vendors.keys(), MODULE['SETTINGS'].keys())
            self.assertTrue(all(re.fullmatch(r'[0-9a-f]{64}', sha) for sha in vendors.values()))
        worlds = MODULE['MANIFEST']['worlds']
        self.assertEqual(worlds.keys(), pins.keys())
        self.assertEqual(sum(map(len, worlds.values())), 12)
        self.assertTrue(all(re.fullmatch(r'[0-9a-f]{64}', sha)
                            for server in worlds.values() for sha in server.values()))

    def test_world_cleanup_changes_only_the_unclaim_block_deletion_flag(self):
        source = (b'usingTowny=true\r\nusingPlotManagementDelete=true\r\n'
                  b'usingPlotManagementRevert=false\r\nusingPlotManagementMayorDelete=true')
        expected = source.replace(b'usingPlotManagementDelete=true', b'usingPlotManagementDelete=false')
        self.assertEqual(MODULE['patch_world'](source), expected)
        with self.assertRaises(ValueError):
            MODULE['patch_world'](source.replace(b'Revert=false', b'Revert=true'))


if __name__ == '__main__':
    unittest.main()
