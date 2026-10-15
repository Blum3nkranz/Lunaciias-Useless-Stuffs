"""Package the requested 0.8.4 build, source and local validation evidence."""
from pathlib import Path
import hashlib
import json
import shutil
import zipfile
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parent.parent
out = root / 'output/lus-0.8.4'
out.mkdir(parents=True, exist_ok=True)
jar = root / 'build/libs/lunaciias-useless-stuffs-0.8.4+26.1.2.jar'
fixture = root / 'work/leap-0.8.4+26.1.2'
tested = fixture / 'run/mods' / jar.name
log = (fixture / 'run/logs/latest.log').read_text(encoding='utf-8', errors='replace')
assert 'LUS_LEAP_SMOKE_COMPLETE checks=26' in log
assert 'LUS_LEAP_SMOKE_FAILED' not in log
with zipfile.ZipFile(jar) as z, zipfile.ZipFile(tested) as native:
    meta = json.loads(z.read('fabric.mod.json'))
    assert meta['version'] == '0.8.4+26.1.2'
    assert meta['license'] == 'GPL-3.0-only'
    assert len(meta['jars']) == 11
    for name in z.namelist():
        assert 'lussmoke' not in name and not name.startswith('knowledge/')
        if name.endswith('.class'):
            assert z.read(name) == native.read(name), name
    for name in ['LeapConfig', 'LeapState', 'ManualLeap']:
        assert f'dev/sanctuaryorbs/{name}.class' in z.namelist()
    for name in ['LeapKeyboardMixin', 'LeapMouseMixin', 'LeapScreenMixin']:
        assert name in json.loads(z.read('lus.mixins.json'))['client']
    assert b'51c1eb006ff33ce537d9e1a227afa65779af5cb3' in z.read('THIRD_PARTY_NOTICES.md')
    for language in ['zh_cn', 'en_us']:
        assert 'leap.menu_only' in json.loads(z.read(f'assets/sanctuary_orbs/lang/{language}.json'))
totals = dict(tests=0, failures=0, errors=0, skipped=0)
for report in (root / 'build/test-results/test').glob('TEST-*.xml'):
    suite = ET.parse(report).getroot()
    for key in totals:
        totals[key] += int(suite.get(key, 0))
assert totals == dict(tests=122, failures=0, errors=0, skipped=0), totals
shutil.copy2(jar, out / jar.name)
archive = out / 'lunaciias-useless-stuffs-source-v0.8.4.zip'
files = [root / name for name in [
    '.gitignore', 'gradlew', 'gradlew.bat', 'gradle.properties', 'build.gradle',
    'settings.gradle', 'LICENSE', 'LICENSE-MIT', 'THIRD_PARTY_NOTICES.md',
    'README.md', 'VALIDATION.md', 'REFERENCES.md', 'ARTWORK.md', 'PERFORMANCE.txt']]
for folder in ['src', 'gradle', 'tools', 'licenses']:
    files.extend(p for p in (root / folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
with zipfile.ZipFile(archive, 'w', zipfile.ZIP_DEFLATED) as z:
    for p in files:
        z.write(p, 'lunaciias-useless-stuffs/' + p.relative_to(root).as_posix())
    sources = list((root / 'build/third-party-sources').glob('*-sources.jar'))
    assert len(sources) == 4
    for p in sources:
        z.write(p, 'lunaciias-useless-stuffs/third_party_sources/' + p.name)
for name in ['README.md', 'VALIDATION.md', 'THIRD_PARTY_NOTICES.md']:
    shutil.copy2(root / name, out / name)
evidence = out / 'validation'
evidence.mkdir(exist_ok=True)
for p in (fixture / 'screenshots').iterdir():
    if p.suffix in ['.png', '.txt']:
        shutil.copy2(p, evidence / p.name)
shutil.copy2(fixture / 'run/logs/latest.log', evidence / 'native.log')
shutil.copytree(root / 'build/test-results/test', evidence / 'junit', dirs_exist_ok=True)
(out / 'SHA256.txt').write_text(''.join(
    hashlib.sha256(p.read_bytes()).hexdigest() + '  ' + p.name + '\n'
    for p in [out / jar.name, archive]), encoding='utf-8')
print(json.dumps({'junit': totals, 'native_checks': 26, 'output': str(out)}, ensure_ascii=False))
