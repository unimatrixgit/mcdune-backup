import unittest

from plugin_dunegroups import enable_backend


class DuneGroupsConfigurationTest(unittest.TestCase):
    def test_only_backend_line_is_inserted(self):
        source = 'native: # settings\r\n  server-key: arrakis\r\nlimits:\r\n  enabled: true\r\n'
        expected = source.replace('  server-key:', '  backend: dunegroups\r\n  server-key:')
        self.assertEqual(enable_backend(source), expected)

    def test_wrong_server_or_existing_backend_is_rejected(self):
        for source in ('native:\n  server-key: caladan\n',
                       'native:\n  backend: legacy\n  server-key: arrakis\n'):
            with self.subTest(source=source), self.assertRaises(ValueError):
                enable_backend(source)


if __name__ == '__main__':
    unittest.main()
