"""Make a staged jlink image self-contained. No writes outside the staging directory."""
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys

home = Path(sys.argv[1]).resolve()
if not home.is_relative_to(Path("build").resolve()) or home.name != "runtime":
    raise ValueError("Expected temporary build/.../runtime")
lib = home / "lib"
staged = {}
pending = [(f, f) for f in lib.rglob("*.dylib") if not f.is_symlink()]
manifest = []

def run(*args):
    return subprocess.check_output(args, text=True)

def resolve(source, dep):
    if dep.startswith(("/usr/lib/", "/System/Library/")):
        return None
    if dep.startswith("/opt/homebrew/opt/"):
        return Path(dep)
    if dep.startswith(("@rpath/", "@loader_path/")):
        if source.is_relative_to(home):
            return None
        return source.parent / Path(dep).name
    if dep.startswith("@executable_path/") and source.is_relative_to(home):
        return None
    raise ValueError(f"Unrecognized dependency of {source.name}: {dep}")

def copy_library(source):
    target = lib / source.name
    if source.name in staged:
        if source.resolve() != staged[source.name].resolve():
            raise ValueError("Conflicting libraries: " + source.name)
        return target
    if target.exists() or not source.resolve().is_relative_to("/opt/homebrew/Cellar"):
        raise ValueError("Unexpected library: " + str(source))
    root = source.parent.parent
    out = home / "legal" / "bundled" / root.name
    out.mkdir(parents=True, exist_ok=True)
    for f in root.iterdir():
        if f.is_file() and f.name.lower().startswith(("license","copying","notice","lgpl","authors")):
            shutil.copyfile(f, out / f.name)
    if not any(out.iterdir()):
        raise ValueError("No license information in " + str(root))
    staged[source.name] = source
    shutil.copyfile(source, target)
    target.chmod(0o755)
    pending.append((target,source))
    manifest.append((root.name, root.resolve().name, source.name, hashlib.sha256(source.read_bytes()).hexdigest()))
    return target

while pending:
    target, source = pending.pop()
    lines = run("otool","-L",str(target)).splitlines()[1:]
    changes = []
    copied = source != target
    for line in lines:
        dep = line.strip().split(" (compatibility")[0]
        if copied and Path(dep).name == source.name:
            changes += ["-id", "@loader_path/" + target.name]
            continue
        path = resolve(source,dep)
        if path is not None:
            dest = copy_library(path)
            changes += ["-change",dep,"@loader_path/" + os.path.relpath(dest,target.parent)]
    if changes:
        target.chmod(0o755)
        run("install_name_tool",*changes,str(target))
        run("codesign","--force","--sign","-",str(target))

with (home / "legal" / "native-components.tsv").open("w") as out:
    print("package","version","library","original_sha256","bundled_sha256",sep="\t",file=out)
    for item in sorted(manifest):
        print(*item,hashlib.sha256((lib/item[2]).read_bytes()).hexdigest(),sep="\t",file=out)
print("Additional local runtime libraries:",len(staged))
