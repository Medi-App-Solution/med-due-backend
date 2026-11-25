import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import urllib.error
import zipfile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import release
import release_preflight


class VersionTests(unittest.TestCase):
    def test_numeric_highest_stable_tag(self):
        tags = ['v1.9.99', 'v1.10.2', 'v1.10.1', 'v99.0.0-rc1',
                'build-900', 'v2.0.0+build.3', 'v01.20.0', '1.99.0']
        self.assertEqual('1.11.0', release.plan(tags, '0.0.1-SNAPSHOT', 'feature/a/b'))
        self.assertEqual('1.10.3', release.plan(tags, '0.0.1-SNAPSHOT', 'fix/fix'))
        self.assertEqual('1.10.3', release.plan(tags, '0.0.1-SNAPSHOT', 'bugfix/a/b'))

    def test_fallback_and_main(self):
        self.assertEqual('0.1.0', release.plan([], '0.0.1-SNAPSHOT', 'feature/a'))
        self.assertEqual('1.3.3', release.plan(['old-build'], '1.3.2', 'fix/a'))
        self.assertEqual('', release.plan(['v1.3.2'], '0.0.1', 'main'))
        self.assertEqual('', release.plan([], '1.0.0', 'feature/'))
        self.assertEqual('', release.plan([], '1.0.0', 'bugfix/'))

    def test_manual_excludes_itself_and_uses_numeric_maximum(self):
        self.assertEqual('2.0.0', release.plan(['v1.3.2', 'v2.0.0'], '0.0.1', 'main', 'v2.0.0'))
        self.assertEqual('1.0.0', release.plan(['v1.0.0'], '0.0.1-SNAPSHOT', 'main', 'v1.0.0'))

    def test_invalid_major(self):
        for tag in ['v1.0.0', 'v3.0.0', 'v2.1.0', 'v2.0.1', 'v2.0.0-rc1', 'v02.0.0']:
            with self.subTest(tag=tag), self.assertRaises(ValueError):
                release.plan(['v1.3.2', tag], '0.0.1', 'main', tag)
        with self.assertRaises(ValueError):
            release.plan(['v1.3.2'], '0.0.1', 'main', 'v2.0.0')
        with self.assertRaises(ValueError):
            release.plan([], '${revision}', 'feature/a')


class FilesTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.previous = os.getcwd()
        os.chdir(self.temp.name)
        self.addCleanup(self.temp.cleanup)
        self.addCleanup(os.chdir, self.previous)

    def test_resolve_rejects_tag_pushes_and_unexpected_events(self):
        for event, ref_type in [('push', 'tag'), ('pull_request', 'branch')]:
            with self.subTest(event=event), patch.dict(os.environ, {
                'GITHUB_EVENT_NAME': event, 'GITHUB_REF_TYPE': ref_type,
                'RELEASE_TAG': '',
            }), self.assertRaises(ValueError):
                release.resolve()

    @patch.object(release, 'git', return_value='v1.3.2')
    @patch.object(release, 'project_version', return_value='0.0.1-SNAPSHOT')
    def test_resolve_branch_outputs(self, project_version, git):
        for branch, version, is_release in [
            ('feature/a', '1.4.0', 'true'),
            ('fix/a', '1.3.3', 'true'),
            ('bugfix/a', '1.3.3', 'true'),
            ('main', '0.0.1-SNAPSHOT', 'false'),
        ]:
            with self.subTest(branch=branch), patch.dict(os.environ, {
                'GITHUB_EVENT_NAME': 'push', 'GITHUB_REF_TYPE': 'branch',
                'GITHUB_REF_NAME': branch, 'GITHUB_SHA': 'abc123',
                'GITHUB_OUTPUT': 'output', 'GITHUB_RUN_ATTEMPT': '1',
                'RELEASE_TAG': '',
            }):
                Path('output').write_text('')
                release.resolve()
                self.assertEqual(
                    f'version={version}\ncommit=abc123\nrelease={is_release}\nmanual=false\n',
                    Path('output').read_text(),
                )

    def test_changes_project_version_without_changing_parent(self):
        Path('pom.xml').write_text('<project xmlns="http://maven.apache.org/POM/4.0.0"><parent><version>4.1.1</version></parent><version>0.0.1-SNAPSHOT</version></project>')
        Path('src/main/resources').mkdir(parents=True)
        Path('src/main/resources/application.yml').write_text('app:\n  version: 0.0.1-SNAPSHOT\n')
        release.set_version('1.4.0')
        self.assertEqual('1.4.0', release.project_version())
        self.assertIn('<parent><version>4.1.1</version>', Path('pom.xml').read_text())
        self.assertIn('  version: 1.4.0', Path('src/main/resources/application.yml').read_text())

    def make_jar(self, embedded='1.4.0'):
        Path('target').mkdir(exist_ok=True)
        with zipfile.ZipFile('target/med-due-backend-1.4.0.jar', 'w') as jar:
            jar.writestr('BOOT-INF/classes/META-INF/build-info.properties', f'build.version={embedded}\n')
            jar.writestr('META-INF/maven/com.medapp/med-due-backend/pom.properties', f'version={embedded}\n')
            jar.writestr('BOOT-INF/classes/application.yml', f'app:\n  version: {embedded}\n')

    @patch.dict(os.environ, {'GITHUB_RUN_NUMBER': '42', 'GITHUB_RUN_ID': '123',
                             'GITHUB_SERVER_URL': 'https://github.com', 'GITHUB_REPOSITORY': 'Org/Repo'})
    def test_bundle_metadata_and_checksums(self):
        self.make_jar()
        release.bundle('1.4.0', 'abc123')
        metadata = json.loads(Path('dist/release-metadata.json').read_text())
        self.assertEqual('abc123', metadata['commit'])
        self.assertEqual('42', metadata['build_number'])
        self.assertEqual('ghcr.io/org/repo:1.4.0', metadata['image'])
        self.assertEqual(2, len(Path('dist/SHA256SUMS').read_text().splitlines()))
        for line in Path('dist/SHA256SUMS').read_text().splitlines():
            digest, filename = line.split('  ')
            self.assertEqual(digest, release.hashlib.sha256(Path('dist', filename).read_bytes()).hexdigest())

    @patch.dict(os.environ, {'GITHUB_RUN_NUMBER': '42', 'GITHUB_RUN_ID': '123',
                             'GITHUB_SERVER_URL': 'https://github.com',
                             'GITHUB_REPOSITORY': 'Org/Repo', 'IS_RELEASE': 'false'})
    def test_main_bundle_keeps_snapshot_and_does_not_claim_published_image(self):
        self.make_jar('0.0.1-SNAPSHOT')
        Path('target/med-due-backend-1.4.0.jar').rename('target/med-due-backend-0.0.1-SNAPSHOT.jar')
        release.bundle('0.0.1-SNAPSHOT', 'abc123')
        metadata = json.loads(Path('dist/release-metadata.json').read_text())
        self.assertEqual('0.0.1-SNAPSHOT', metadata['version'])
        self.assertIsNone(metadata['image'])

    @patch.dict(os.environ, {'GITHUB_RUN_NUMBER': '42', 'GITHUB_RUN_ID': '123',
                             'GITHUB_SERVER_URL': 'https://github.com', 'GITHUB_REPOSITORY': 'Org/Repo'})
    def test_bundle_rejects_unexpected_files(self):
        self.make_jar()
        Path('dist').mkdir()
        Path('dist/unexpected.jar').touch()
        with self.assertRaises(ValueError):
            release.bundle('1.4.0', 'abc')

    def test_rejects_missing_empty_multiple_or_wrong_version_jars(self):
        with self.assertRaises(ValueError):
            release.bundle('1.4.0', 'abc')
        Path('target').mkdir()
        Path('target/med-due-backend-1.4.0.jar').touch()
        with self.assertRaises(ValueError):
            release.bundle('1.4.0', 'abc')
        self.make_jar('1.3.2')
        with self.assertRaises(ValueError):
            release.bundle('1.4.0', 'abc')
        self.make_jar()
        Path('target/med-due-backend-1.3.2.jar').touch()
        with self.assertRaises(ValueError):
            release.bundle('1.4.0', 'abc')

    def test_resolves_annotated_tag_to_exact_commit_and_rejects_rerun(self):
        subprocess.run(['git', 'init', '-q'], check=True)
        subprocess.run(['git', 'config', 'user.name', 'Test'], check=True)
        subprocess.run(['git', 'config', 'user.email', 'test@example.org'], check=True)
        Path('pom.xml').write_text('<project xmlns="http://maven.apache.org/POM/4.0.0"><version>0.0.1-SNAPSHOT</version></project>')
        subprocess.run(['git', 'add', '.'], check=True)
        subprocess.run(['git', 'commit', '-qm', 'test'], check=True)
        commit = release.git('rev-parse', 'HEAD')
        subprocess.run(['git', 'tag', '-a', 'v1.0.0', '-m', 'major'], check=True)
        Path('next').touch()
        subprocess.run(['git', 'add', '.'], check=True)
        subprocess.run(['git', 'commit', '-qm', 'next'], check=True)
        with patch.dict(os.environ, {'GITHUB_EVENT_NAME': 'workflow_dispatch', 'RELEASE_TAG': 'v1.0.0',
                                    'GITHUB_SHA': release.git('rev-parse', 'HEAD'), 'GITHUB_REF_NAME': 'main',
                                    'GITHUB_OUTPUT': 'output', 'GITHUB_RUN_ATTEMPT': '1'}):
            release.resolve()
            self.assertIn(f'commit={commit}\n', Path('output').read_text())
            self.assertIn('version=1.0.0\n', Path('output').read_text())
            with patch.dict(os.environ, {'GITHUB_RUN_ATTEMPT': '2'}), self.assertRaises(ValueError):
                release.resolve()


class PreflightTests(unittest.TestCase):
    @patch('urllib.request.urlopen')
    def test_only_404_is_treated_as_missing(self, request):
        for status in [401, 403, 429, 500]:
            request.side_effect = urllib.error.HTTPError('https://example.org', status, 'error', {}, None)
            with self.assertRaises(urllib.error.HTTPError):
                release_preflight.get('https://example.org', missing_ok=True)
            request.side_effect.close()
        request.side_effect = urllib.error.HTTPError('https://example.org', 404, 'missing', {}, None)
        self.assertIsNone(release_preflight.get('https://example.org', missing_ok=True))

    @patch.dict(os.environ, {'GITHUB_REPOSITORY': 'Org/Repo', 'GH_TOKEN': 'test',
                             'GITHUB_API_URL': 'https://api.github.com', 'GITHUB_ACTOR': 'test'})
    @patch.object(release_preflight, 'get')
    def test_existing_release_or_image_blocks_publication(self, request):
        request.return_value = b'{}'
        with self.assertRaises(ValueError):
            release_preflight.check('1.0.0')
        request.side_effect = [None, b'{"token":"test"}', b'{}']
        with self.assertRaises(ValueError):
            release_preflight.check('1.0.0')
        request.side_effect = [None, b'{"token":"test"}', None]
        release_preflight.check('1.0.0')

