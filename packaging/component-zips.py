"""Create independent application bundles without publishing or using Git metadata."""
import os
import re
import sys
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parents[1]
dist = root / "dist"
cache = Path(os.environ.get("PROPLANTUML_MAVEN_CACHE", Path.home()/".m2/repository"))
version = (root/"VERSION").read_text().strip()
assert re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+",version)

def jars(component):
    entries = {name:root/"build"/name for name in ("ProPlantUML-core.jar", f"ProPlantUML-{component}.jar")}
    for name in ("jackson-core","jackson-databind","jackson-annotations"):
        filename=f"{name}-2.19.4.jar"
        entries[filename]=cache/"com/fasterxml/jackson/core"/name/"2.19.4"/filename
    return {"lib/"+name:path for name,path in entries.items()}

def tree(directory,prefix=None):
    base=root/directory
    return {f"{prefix or directory}/{p.relative_to(base).as_posix()}":p for p in base.rglob("*")
            if p.is_file() and p.suffix in {".js",".mjs",".ts",".json",".html",".css",".md",".java",".xml",".sh",".txt"}
            and all(not part.startswith(".") for part in p.relative_to(base).parts)
            and "node_modules" not in p.relative_to(base).parts and not p.is_symlink()}

for kind in sys.argv[1:] or ["ServerWeb","ConfluenceSandbox"]:
    files={"LICENSE":root/"LICENSE","NOTICE":root/"NOTICE","VERSION":root/"VERSION"}
    if kind=="ServerWeb":
        files.update(jars("server"))
        for directory in ("web","server","contracts"):
            files.update(tree(directory))
        for name in ("Dockerfile","build-local.sh","README.md"):
            path=root/"render-worker"/name
            if path.exists():files["render-worker/"+name]=path
        files["README.md"]=root/"server/README.md"
    elif kind=="ConfluenceSandbox":
        files.update(jars("confluence-sandbox"))
        files.update(tree("adapters/confluence-sandbox/public","public"))
        files["README.md"]=root/"adapters/confluence-sandbox/README.md"
    else:
        raise SystemExit("Unknown component")

    dist.mkdir(exist_ok=True)
    label=f"ProPlantUML-{kind}-{version}"
    path=dist/(label+".zip")
    with zipfile.ZipFile(path,"w",compression=zipfile.ZIP_DEFLATED) as archive:
        for name, file in sorted(files.items()):
            entry=zipfile.ZipInfo(label+"/"+name,(2025,1,1,0,0,0))
            entry.create_system=3
            entry.external_attr=(0o100755 if name.endswith(".sh") else 0o100644)<<16
            archive.writestr(entry,file.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
    print(path.name)
