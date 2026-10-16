"""Package the two 0.9.12 editions and their complete corresponding source.

Run both Gradle builds and their isolated smoke fixtures first. Git's index is the
source allow-list: local game data, credentials, Wiki data and past releases are
never swept into the archive. This script does not upload or install anything.
"""
from pathlib import Path
import hashlib
import json
import re
import shutil
import subprocess
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parent.parent
VERSION = "0.9.12"
TESTED_VERSION = "0.9.11"
OUT = ROOT / "output" / f"lus-{VERSION}"
OUT.mkdir(parents=True, exist_ok=True)
summary = {"version": VERSION, "minecraft": "26.1.2", "java": 25,
           "live_server_tested": False, "devonian_retested": True, "editions": {}}
assets = []
for edition, tests, compatibility in [
    ("cheat", 298, "both"),
    ("legit", 219, "none"),
]:
    version = f"{VERSION}-{edition}+26.1.2"
    build = ROOT / "build" / edition
    jar = build / "libs" / f"lunaciias-useless-stuffs-{version}.jar"
    log = (ROOT / "work" / f"fix5-0911-final-native-{edition}-{compatibility}.log").read_text(encoding="utf-8", errors="replace")
    result = re.search(r"LUS_VISUAL_SMOKE_COMPLETE checks=(\d+)", log)
    assert result and "SMOKE_FAILED" not in log
    checks = int(result[1])
    totals = {key: 0 for key in ("tests", "failures", "errors", "skipped")}
    for path in (build / "test-results/test").glob("TEST-*.xml"):
        attributes = ET.parse(path).getroot().attrib
        for key in totals:
            totals[key] += int(attributes.get(key, 0))
    assert totals == dict(tests=tests, failures=0, errors=0, skipped=0), totals
    tested_version = f"{TESTED_VERSION}-{edition}+26.1.2"
    tested = ROOT / "work" / f"visual-{tested_version}-{compatibility}" / "run/mods" / f"lunaciias-useless-stuffs-{tested_version}.jar"
    with zipfile.ZipFile(jar) as final, zipfile.ZipFile(tested) as reference:
        assert set(final.namelist()) == set(reference.namelist())
        for name in final.namelist():
            if name == "fabric.mod.json":
                release_metadata = json.loads(final.read(name))
                tested_metadata = json.loads(reference.read(name))
                assert release_metadata.pop("version") == version
                assert tested_metadata.pop("version") == tested_version
                assert release_metadata == tested_metadata, "Only the release version may differ"
                continue
            assert final.read(name) == reference.read(name), name
        metadata = json.loads(final.read("fabric.mod.json"))
        assert metadata["version"] == version and metadata["custom"]["lusEdition"] == edition
        assert not any("Smoke" in n or n.startswith("knowledge/") for n in final.namelist())
        if edition == "legit":
            removed = ("ManualLeap", "LeapState", "LeapConfig", "HollowsScanner", "HollowsPatterns",
                       "HollowsScan", "GrottoPaneCounter", "FishingCycle", "HollowsPacketMixin", "FishingPacketMixin", "LeapScreenMixin",
                       "AutoFishing", "AutoClicker", "AutoClickerConfig", "AutoExperiments", "ExperimentConfig", "ExperimentRewards",
                       "SuperpairsHandler", "SequenceExperiment", "RareRewardScreen", "AutoClickInputMixin", "MinecraftClickAccess", "ExperimentPacketMixin")
            assert not any(Path(n).stem.split("$")[0] in removed for n in final.namelist())
            fishing = final.read("dev/sanctuaryorbs/FishingHelper.class")
            for symbol in (b"useItem", b"setDown", b"setXRot", b"setYRot", b"FishingCycle", b"scheduleOptional"):
                assert symbol not in fishing, symbol
    shutil.copy2(jar, OUT / jar.name)
    assets.append(OUT / jar.name)
    summary["editions"][edition] = {"junit": totals, "full_native_checks":checks, "compatibility":compatibility,
        "native_tested_version":tested_version, "identical_to_native_tested_except_version":True,
        "sha256": hashlib.sha256(jar.read_bytes()).hexdigest()}

source = OUT / f"lunaciias-useless-stuffs-source-v{VERSION}.zip"
tracked = subprocess.check_output(["git", "ls-files", "-z"], cwd=ROOT).decode("utf-8").split("\0")
assert "gradle/editions.gradle" in tracked and "src/main/java/dev/sanctuaryorbs/BuildEdition.java" in tracked
with zipfile.ZipFile(source, "w", zipfile.ZIP_DEFLATED) as archive:
    for relative in filter(None, tracked):
        assert not relative.startswith(("work/", "output/", "knowledge/", "build/", ".gradle/")), relative
        archive.write(ROOT / relative, "lunaciias-useless-stuffs/" + relative)
    dependencies = list((ROOT / "build/cheat/third-party-sources").glob("*-sources.jar"))
    assert len(dependencies) == 4, "Modern UI Core and three Arc3D source archives are required"
    for dependency in dependencies:
        archive.write(dependency, "lunaciias-useless-stuffs/third_party_sources/" + dependency.name)
assets.append(source)
evidence = OUT / "validation-summary.json"
evidence.write_text(json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
assets.append(evidence)
for name in ("README.md", "VALIDATION.md", "THIRD_PARTY_NOTICES.md", "CONTAINER_FEATURES.md"):
    shutil.copy2(ROOT / name, OUT / name)
(OUT / "SHA256.txt").write_text("".join(hashlib.sha256(p.read_bytes()).hexdigest() + "  " + p.name + "\n" for p in assets), encoding="utf-8")
print(json.dumps(summary, ensure_ascii=False, indent=2))
