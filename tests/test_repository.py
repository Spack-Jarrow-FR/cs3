"""Regression tests for publication constraints; no Android/runtime claims."""
import importlib.util
import json
from pathlib import Path
import shutil
import tempfile
import unittest
from unittest.mock import patch
import zipfile

PROJECT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location('repository', PROJECT / 'scripts/repository.py')
repository = importlib.util.module_from_spec(spec)
spec.loader.exec_module(repository)


class RepositoryTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        for name in ('repository.json', 'AnimeSama.cs3'):
            shutil.copyfile(PROJECT / name, self.root / name)
        shutil.copytree(PROJECT / 'plugins/AnimeSama', self.root / 'plugins/AnimeSama')
        config_path = self.root / 'repository.json'
        config = json.loads(config_path.read_text())
        config['legacyAliases'] = {'AnimeSama.cs3': 'plugins/AnimeSama/AnimeSama.cs3'}
        config_path.write_text(json.dumps(config))
        (self.root / 'sources/AnimeSama').mkdir(parents=True)
        self.root_patch = patch.object(repository, 'ROOT', self.root)
        self.root_patch.start()
        self.baseline = json.loads(repository.generate()['plugins.json'])

    def tearDown(self):
        self.root_patch.stop()
        self.temp.cleanup()

    def metadata(self, mutate):
        p = self.root / 'plugins/AnimeSama/plugin.json'
        meta = json.loads(p.read_text())
        mutate(meta)
        p.write_text(json.dumps(meta))

    def test_existing_catalogue_roundtrip(self):
        generated = repository.generate()
        self.assertEqual(json.loads(generated['plugins.json'])[0]['fileSize'], (self.root / 'AnimeSama.cs3').stat().st_size)
        self.assertIn('/plugins/AnimeSama/AnimeSama.cs3', generated['plugins.json'])

    def test_changed_binary_requires_version_increase(self):
        p = self.root / 'plugins/AnimeSama/AnimeSama.cs3'
        with zipfile.ZipFile(p, 'a') as z:
            z.comment = b'changed-binary'
        shutil.copyfile(p, self.root / 'AnimeSama.cs3')
        with patch.object(repository, 'previous_catalogue', return_value=self.baseline):
            with self.assertRaisesRegex(ValueError, 'version increase'):
                repository.generate('main')

    def test_removed_plugin_is_rejected(self):
        previous = self.baseline + [{**self.baseline[0], 'internalName': 'OtherPlugin'}]
        with patch.object(repository, 'previous_catalogue', return_value=previous):
            with self.assertRaisesRegex(ValueError, 'Existing plugin removed'):
                repository.generate('main')

    def test_manifest_version_must_match(self):
        self.metadata(lambda m: m.update(version=m['version'] + 1))
        with self.assertRaisesRegex(ValueError, 'Manifest version mismatch'):
            repository.generate()

    def test_unregistered_binary_is_rejected(self):
        shutil.copyfile(self.root / 'AnimeSama.cs3', self.root / 'plugins/AnimeSama/Orphan.cs3')
        with self.assertRaisesRegex(ValueError, 'Unregistered binaries'):
            repository.generate()

    def test_stale_alias_is_rejected(self):
        (self.root / 'AnimeSama.cs3').write_bytes(b'invalid alias')
        with self.assertRaisesRegex(ValueError, 'Stale legacy alias'):
            repository.generate()

    def test_case_insensitive_duplicate_is_rejected(self):
        target = self.root / 'plugins/animesama'
        target.mkdir()
        data = json.loads((self.root / 'plugins/AnimeSama/plugin.json').read_text())
        data['internalName'] = 'animesama'
        (target / 'plugin.json').write_text(json.dumps(data))
        with self.assertRaisesRegex(ValueError, 'Duplicate identifier'):
            repository.generate()

    def test_second_plugin_preserves_first(self):
        target = self.root / 'plugins/ExamplePlugin'
        target.mkdir()
        data = json.loads((self.root / 'plugins/AnimeSama/plugin.json').read_text())
        data.update(internalName='ExamplePlugin', name='Example', sourceDirectory='sources/ExamplePlugin')
        (target / 'plugin.json').write_text(json.dumps(data))
        (target / 'README.md').write_text('Synthetic structural fixture only')
        (self.root / 'sources/ExamplePlugin').mkdir(parents=True)
        with zipfile.ZipFile(self.root / 'AnimeSama.cs3') as old, zipfile.ZipFile(target / 'ExamplePlugin.cs3', 'w') as new:
            for name in old.namelist():
                content = old.read(name)
                if name == 'manifest.json':
                    manifest = json.loads(content)
                    manifest['name'] = 'ExamplePlugin'
                    content = json.dumps(manifest).encode()
                new.writestr(name, content)
        with patch.object(repository, 'previous_catalogue', return_value=self.baseline):
            result = json.loads(repository.generate('main')['plugins.json'])
        self.assertEqual([x['internalName'] for x in result], ['AnimeSama', 'ExamplePlugin'])
        self.assertEqual(result[0]['fileHash'], self.baseline[0]['fileHash'])


if __name__ == '__main__':
    unittest.main()
