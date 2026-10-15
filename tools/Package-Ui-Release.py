"""Package 0.8.10 only after matching the final code/resources to both tested clients."""
from pathlib import Path
import hashlib,json,shutil,zipfile,xml.etree.ElementTree as ET

root=Path(__file__).resolve().parent.parent
out=root/'output/lus-0.8.10';out.mkdir(parents=True,exist_ok=True)
jar=root/'build/libs/lunaciias-useless-stuffs-0.8.10+26.1.2.jar'
for log in ['native-v0810-devonian.log','native-v0810-no-devonian.log']:
    text=(root/'work'/log).read_text(encoding='utf-8',errors='replace')
    assert 'LUS_PIXEL_SMOKE_UI_COMPLETE checks=88' in text and 'LUS_PIXEL_SMOKE_FAILED' not in text
for tested in [root/'work/validated-v0810-no-devonian.jar',root/'work/pixel-hud-0.8.10+26.1.2/run/mods'/jar.name]:
    with zipfile.ZipFile(jar) as final,zipfile.ZipFile(tested) as native:
        assert set(final.namelist())==set(native.namelist())
        for name in final.namelist():
            if name in ['ARTWORK.md','THIRD_PARTY_NOTICES.md']:continue
            assert final.read(name)==native.read(name),f'Untested runtime change: {name}'
        meta=json.loads(final.read('fabric.mod.json'))
        assert meta['version']=='0.8.10+26.1.2' and meta['id']=='sanctuary_orbs'
        assert not any(n.startswith('knowledge/') or 'lussmoke' in n or 'gloss_' in n or 'textures/hud/selected/' in n for n in final.namelist())
        assert 'dev/sanctuaryorbs/NativeUi.class' in final.namelist()
totals={k:0 for k in ['tests','failures','errors','skipped']}
for file in (root/'build/test-results/test').glob('TEST-*.xml'):
    report=ET.parse(file).getroot()
    for key in totals:totals[key]+=int(report.attrib.get(key,0))
assert totals==dict(tests=150,failures=0,errors=0,skipped=0),totals
shutil.copy2(jar,out/jar.name)
archive=out/'lunaciias-useless-stuffs-source-v0.8.10.zip'
files=[root/f for f in ['.gitignore','AGENTS.md','gradlew','gradlew.bat','gradle.properties','build.gradle','settings.gradle','LICENSE','LICENSE-MIT','THIRD_PARTY_NOTICES.md','README.md','VALIDATION.md','REFERENCES.md','ARTWORK.md','PERFORMANCE.txt']]
for directory in ['src','gradle','tools','licenses','output/gothic-ui-choices']:
    files.extend(p for p in (root/directory).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,'lunaciias-useless-stuffs/'+p.relative_to(root).as_posix())
    sources=list((root/'build/third-party-sources').glob('*-sources.jar'));assert len(sources)==4
    for p in sources:z.write(p,'lunaciias-useless-stuffs/third_party_sources/'+p.name)
    assert not any('/knowledge/' in n for n in z.namelist())
evidence=out/'validation';evidence.mkdir(exist_ok=True)
for file in ['native-v0810-devonian.log','native-v0810-no-devonian.log','build-v0810-final.log']:
    shutil.copy2(root/'work'/file,evidence/file)
for file in ['README.md','ARTWORK.md','VALIDATION.md','THIRD_PARTY_NOTICES.md']:shutil.copy2(root/file,out/file)
screens=root/'work/pixel-hud-0.8.10+26.1.2/screenshots'
for name in ['01-gothic.png','02-vanilla.png','03-pink.png','04-silver_lace.png','05-narrow-large.png','06-small-static.png','07-mana-only-custom.png','08-life-only-custom.png','10-inline-binding.png','17-glass-clickgui.png','19-glass-home.png','22-scroll-bottom.png','23-glass-overlap.png','27-large-spacing.png','32-font-scrollbar.png','34-after-resource-reload.png','35-mixed-module-notifications.png','36-window-dragged.png','37-scrolled-window-dragged.png','38-orb-border-settings.png','39-zero-gap-wide-border.png','40-maximum-gap.png','41-hidden-border.png','42-per-rule-advanced.png','43-per-rule-simple.png','44-dropdown-opening.png','45-complete-english-labels.png','46-window-opening.png','47-window-closing.png','48-dropdown-closing.png','49-sidebar-opening.png','50-narrow-labels.png','51-chinese-labels.png']:
    shutil.copy2(screens/name,evidence/name)
hashes='\n'.join(hashlib.sha256(p.read_bytes()).hexdigest()+'  '+p.name for p in [out/jar.name,archive])+'\n'
(out/'SHA256.txt').write_text(hashes,encoding='utf-8')
print(json.dumps({'jar':str(out/jar.name),'source':str(archive),'junit':totals,'native_checks_per_environment':88,'sha256':hashlib.sha256(jar.read_bytes()).hexdigest()},ensure_ascii=False,indent=2))



