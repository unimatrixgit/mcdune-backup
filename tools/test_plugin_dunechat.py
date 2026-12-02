import unittest

from plugin_dunechat import enable_modern_discord


class DiscordConfigTest(unittest.TestCase):
    def test_only_the_two_reviewed_settings_change(self):
        source = 'Channels: {}\r\nUseModernPaperChatEvent: false # Paper\r\nBotToken: example\r\n'
        expected = source.replace('false # Paper\r\n', 'true # Paper\r\nRespectChatPlugins: true\r\n')
        self.assertEqual(enable_modern_discord(source), expected)

    def test_unexpected_settings_are_rejected(self):
        for source in ('UseModernPaperChatEvent: true\n',
                       'UseModernPaperChatEvent: false\nRespectChatPlugins: false\n'):
            with self.subTest(source=source), self.assertRaises(ValueError):
                enable_modern_discord(source)


if __name__ == '__main__':
    unittest.main()
