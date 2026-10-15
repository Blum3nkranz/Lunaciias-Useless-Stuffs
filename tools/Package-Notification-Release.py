"""Package only the exact runtime tested in both isolated clients. Never install it."""
from pathlib import Path
import hashlib,json,re,shutil,zipfile,xml.etree.ElementTree as ET
root=Path(__file__).resolve().parent.parent
version='0.9.2';full=version+'+26.1.2'
out=root/('output/lus-'+version);out.mkdir(parents=True,exist_ok=True)
jar=root/f'build/libs/lunaciias-useless-stuffs-{full}.jar'
logs=['native-v092-no-devonian.log','native-v092-devonian.log']
for log in logs:
    text=(root/'work'/log).read_text(encoding='utf-8',errors='replace')
    assert 'LUS_PIXEL_SMOKE_COMPLETE checks=196' in text and 'LUS_PIXEL_SMOKE_FAILED' not in text,log
leap_log=(root/'work/native-v092-leap.log').read_text(encoding='utf-8',errors='replace')
assert 'LUS_LEAP_SMOKE_FAILED' not in leap_log
leap_checks=int(re.search(r'LUS_LEAP_SMOKE_COMPLETE checks=(\d+)',leap_log).group(1))
assert leap_checks>=25
for tested in [root/'work/validated-v092-no-devonian.jar',root/'work/validated-v092-devonian.jar',root/'work/validated-v092-leap.jar']:
    with zipfile.ZipFile(jar) as final,zipfile.ZipFile(tested) as native:
        assert set(final.namelist())==set(native.namelist())
        for name in final.namelist():
            if name in {'SKYDIAO_PORT.md','THIRD_PARTY_NOTICES.md'}:continue
            assert final.read(name)==native.read(name),f'Untested runtime change: {name}'
        meta=json.loads(final.read('fabric.mod.json'));assert meta['version']==full
        assert any('hypixel-mod-api' in n for n in final.namelist())
        assert not any(n.startswith('knowledge/') or 'lussmoke' in n or 'AdventureSmoke' in n or 'NotificationSmoke' in n or 'textures/hud/selected/' in n for n in final.namelist())
        for cls in ['NotificationConfig','NotificationStack','NotificationHud','GrottoPaneCounter','HollowsScanner','CustomEsp']:assert 'dev/sanctuaryorbs/'+cls+'.class' in final.namelist()
totals={k:0 for k in ['tests','failures','errors','skipped']}
for file in (root/'build/test-results/test').glob('TEST-*.xml'):
    report=ET.parse(file).getroot()
    for key in totals:totals[key]+=int(report.attrib.get(key,0))
assert totals==dict(tests=181,failures=0,errors=0,skipped=0),totals
shutil.copy2(jar,out/jar.name)
archive=out/f'lunaciias-useless-stuffs-source-v{version}.zip'
files=[root/f for f in ['.gitignore','AGENTS.md','gradlew','gradlew.bat','gradle.properties','build.gradle','settings.gradle','LICENSE','LICENSE-MIT','THIRD_PARTY_NOTICES.md','README.md','VALIDATION.md','REFERENCES.md','ARTWORK.md','PERFORMANCE.txt','SKYDIAO_PORT.md']]
for directory in ['src','gradle','tools','licenses','output/gothic-ui-choices']:
    files.extend(p for p in (root/directory).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,'lunaciias-useless-stuffs/'+p.relative_to(root).as_posix())
    for p in (root/'build/third-party-sources').glob('*-sources.jar'):z.write(p,'lunaciias-useless-stuffs/third_party_sources/'+p.name)
    assert not any('/knowledge/' in n for n in z.namelist())
evidence=out/'validation';evidence.mkdir(exist_ok=True)
for file in logs+['build-v092-final.log','native-v092-leap.log']:shutil.copy2(root/'work'/file,evidence/file)
for file in ['README.md','VALIDATION.md','THIRD_PARTY_NOTICES.md','SKYDIAO_PORT.md']:shutil.copy2(root/file,out/file)
shutil.copy2(root/'work/skydiao-review/port-source-checks.json',evidence/'port-source-checks.json')
for p in (root/'build/test-results/test').glob('TEST-*.xml'):shutil.copy2(p,evidence/p.name)
for p in (root/f'work/pixel-hud-{full}/screenshots').glob('*.png'):
    if p.name.startswith(('45-','51-','65-','66-','67-','68-','69-','70-')):shutil.copy2(p,evidence/p.name)
for p in (root/f'work/leap-{full}/screenshots').glob('*.png'):shutil.copy2(p,evidence/('leap-'+p.name))
hashes='\n'.join(hashlib.sha256(p.read_bytes()).hexdigest()+'  '+p.name for p in [out/jar.name,archive])+'\n'
(out/'SHA256.txt').write_text(hashes,encoding='utf-8')
result={'jar':str(out/jar.name),'source':str(archive),'junit':totals,'native_checks_per_environment':196,'leap_native_checks':leap_checks,'sha256':hashlib.sha256(jar.read_bytes()).hexdigest(),'installation_record':'installation.json is written after successful user-client installation','hypixel_connected':False}
(evidence/'summary.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(result,ensure_ascii=False,indent=2))
