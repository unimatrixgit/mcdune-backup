"""Guard the real push status required before merging plugin changes.

Intentionally checks the committed workflow without a third-party YAML loader.
The existing scoped-release conditions are pinned. New exclusions and
event/job renames fail closed.
"""
from hashlib import sha256
from pathlib import Path
import re
import unittest

WORKFLOW = Path(__file__).resolve().parents[1] / '.forgejo/workflows/plugins.yml'
SCOPED_RELEASE_CONDITIONS = 'fd6969017a46714d1e92a577e8c87d29455a2b79b7940e9332590f9628a4fd38'
CHECKS = (
    'test_plugin_ci_policy.py', 'test_plugin_pillager_profile.py', 'test_plugin_pillager_art.py', 'test_plugin_fleet_install.py',
    'test_plugin_menu_pack.py', 'test_plugin_backend_abi.py',
    'test_plugin_fleet_rollback.py', 'test_plugin_resource_pack.py',
    'test_plugin_vanilla_art.py', 'test_plugin_pack_properties.py',
    'test_gameplay_resourcepack.py',
)


def validate(text):
    lines = [line for line in text.splitlines() if line.strip() and not line.lstrip().startswith('#')]
    conditions = [line for line in lines if re.match(r'^\s*if:', line)]
    if sha256('\n'.join(conditions).encode()).hexdigest() != SCOPED_RELEASE_CONDITIONS:
        raise ValueError('Scoped release conditions changed without policy review')
    normalized = '\n'.join(line for line in lines if not re.match(r'^\s*if:', line))
    expected = "name: DuneRealms Plugin CI\non:\n  workflow_dispatch:\n  push:\n    branches: ['**']\njobs:\n  plugins:\n    runs-on: dune-ci\n    steps:"
    if not normalized.startswith(expected + '\n'):
        raise ValueError('Keep the plugins push check on every branch, without path/event/job exclusions')
    for command in ('fetch --depth=1', '"$GITHUB_SHA"', 'git checkout --detach FETCH_HEAD',
                    'gradle --no-daemon -p "$module" :test :jar'):
        if command not in text:
            raise ValueError('Missing exact-source build: ' + command)
    modules = re.search(r'^\s*modules=\(([^)]+)\)', text, re.M)
    if not modules or set(modules[1].split()) != {
        'DuneEss', 'DuneLobby', 'DuneLobbyAccount', 'DuneNPC', 'DuneRealms-minecraft-only',
        'DuneRealmsGUI', 'DuneTerrain', 'JarvisConnector', 'DuneMenus', 'DuneGroups',
    }:
        raise ValueError('All ten source modules must retain tests and compilation')
    for script in CHECKS:
        if 'python3 tools/' + script + ' -v' not in text:
            raise ValueError('Missing release regression check: ' + script)
    for command in ('python3 tools/plugin_navigator_transition.py --stage-pillager-baseline',
                    'python3 tools/plugin_navigator_transition.py --historical-jarvis'):
        if command not in text:
            raise ValueError('Missing Navigator transition check: ' + command.strip())
    if re.search(r'^\s*continue-on-error:', text, re.M):
        raise ValueError('Do not skip or ignore required build steps')
    # Checkout, the two scoped groups and the two general groups fail on errors.
    if text.count('set -euo pipefail') != 5:
        raise ValueError('Checkout, build and validation groups must fail on errors')


class PluginCIPolicyTests(unittest.TestCase):
    def setUp(self):
        self.text = WORKFLOW.read_text(encoding='utf-8')

    def test_committed_workflow_covers_feature_and_documentation_pushes(self):
        validate(self.text)

    def test_main_only_and_path_filtered_pushes_are_rejected(self):
        for replacement in ('branches: [main]', "branches: ['**']\n    paths: ['Dune*/**']",
                            "branches: ['**']\n    paths-ignore: ['docs/**']"):
            with self.subTest(replacement=replacement), self.assertRaises(ValueError):
                validate(self.text.replace("branches: ['**']", replacement))

    def test_shared_gradle_outputs_have_a_single_lane(self):
        modules = re.search(r"modules=\(([^)]+)\)", self.text).group(1).split()
        for consumer in modules:
            settings = WORKFLOW.parents[2] / consumer / "settings.gradle.kts"
            if settings.exists():
                for dependency in re.findall(r'file\("\.\./([^"]+)"\)', settings.read_text()):
                    if dependency in modules:
                        self.assertEqual(modules.index(consumer) % 2, modules.index(dependency) % 2, consumer)

    def test_status_context_renames_and_dispatch_only_are_rejected(self):
        for old, new in (('name: DuneRealms Plugin CI', 'name: Renamed'),
                         ('  plugins:', '  build:'), ('  push:', '  pull_request:')):
            with self.subTest(new=new), self.assertRaises(ValueError):
                validate(self.text.replace(old, new, 1))

    def test_new_scoped_exclusions_are_rejected(self):
        with self.assertRaises(ValueError):
            validate(self.text.replace('    runs-on:', '    if: false\n    runs-on:', 1))

    def test_regression_check_removal_and_ignored_failures_are_rejected(self):
        for script in CHECKS:
            with self.subTest(script=script), self.assertRaises(ValueError):
                validate(self.text.replace('python3 tools/' + script + ' -v', 'true'))
        with self.assertRaises(ValueError):
            validate(self.text.replace('    runs-on:', '    continue-on-error: true\n    runs-on:', 1))

    def test_missing_module_and_unpinned_checkout_are_rejected(self):
        for old, new in ((' DuneGroups ', ' '), ('git checkout --detach FETCH_HEAD', 'git checkout main')):
            with self.subTest(old=old), self.assertRaises(ValueError):
                validate(self.text.replace(old, new))

    def test_legacy_baseline_and_navigator_candidate_both_remain_checked(self):
        for command in ('python3 tools/plugin_navigator_transition.py --stage-pillager-baseline',
                        'python3 tools/plugin_navigator_transition.py --historical-jarvis'):
            with self.subTest(command=command), self.assertRaises(ValueError):
                validate(self.text.replace(command, ''))


if __name__ == '__main__':
    unittest.main()
