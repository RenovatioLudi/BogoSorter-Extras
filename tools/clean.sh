#!/usr/bin/env bash
# tools/clean.sh [--dry-run] [--runs-only] [--before <epoch>]: frees disk space in this mod folder.
#   Versions/          Gradle output (.gradle/, build/, run/ and the like) goes; the release jars in build/libs stay, and so
#                      does the small generated source tree, which tools/sync.py checks before the next build.
#   tools/shots/out/   runs older than the newest PASS of the same version, loader, GUI scale, viewer and script go. A run
#                      newer than that PASS (a failure since) stays until a later PASS, and so does every run of a
#                      configuration that never passed. A folder without run.sh's jars.txt is not a run and stays.
# acceptance/ (reference images, sealed files), dist/ and state/ are never touched, and nothing git does not ignore.
# --dry-run lists what would go. It refuses while a build or test of this mod runs.
# --before <epoch>: only runs older than that time, Versions/ is left alone (tools/verify.sh uses this).
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
exec python3 -I - "$ROOT" "$@" <<'PY'
import glob, os, re, shutil, subprocess, sys

root, args = os.path.realpath(sys.argv[1]), sys.argv[2:]
dry = runs_only = False
before = None
while args:
    a = args.pop(0)
    if a == "--dry-run": dry = True
    elif a == "--runs-only": runs_only = True
    elif a == "--before" and args and args[0].isdigit(): before, runs_only = int(args.pop(0)), True
    else: sys.exit("usage: tools/clean.sh [--dry-run] [--runs-only] [--before <epoch>]")
mod = os.path.basename(root)
modid = re.search(r"^mod_id *= *(\S+)", open(f"{root}/src/gradle.properties").read(), re.M).group(1)

def busy():
    """Builds and test runs of this mod that are going or waiting."""
    scripts = {"build.sh", "test.sh", "verify.sh", "run.sh", "remote.sh", "done-check.sh", "accept.sh", "gradlew"}
    mine, p = set(), os.getpid()
    while p > 1:
        mine.add(p)
        p = int(open(f"/proc/{p}/stat").read().rsplit(")", 1)[1].split()[1])
    found = []
    for d in glob.glob("/proc/[0-9]*"):
        pid = int(d[6:])
        if pid in mine: continue
        try:
            argv = open(d + "/cmdline", "rb").read().decode(errors="replace").split("\0")
            if not (any(os.path.basename(a) in scripts for a in argv[:4]) or any("GradleWrapperMain" in a for a in argv)):
                continue
            cwd = os.path.realpath(d + "/cwd")
            env = open(d + "/environ", "rb").read().decode(errors="replace").split("\0")
        except OSError:
            continue
        inside = lambda s: s == root or s.startswith(root + "/")
        if (inside(cwd) or "QOL_ROOT=" + root in env or any(inside(a) for a in argv)
                or (any(a.endswith("remote.sh") for a in argv) and mod in argv)):
            found.append(f"  {pid} {' '.join(argv)[:150]}")
    return found

def ignored(rel):
    """True when git ignores the folder and tracks nothing in it."""
    git = ["git", "-C", root]
    return (subprocess.run(git + ["check-ignore", "-q", rel]).returncode == 0
            and not subprocess.run(git + ["ls-files", "--", rel], capture_output=True).stdout)

def size(path):
    if os.path.islink(path) or os.path.isfile(path): return os.lstat(path).st_blocks * 512
    return sum(os.lstat(os.path.join(d, f)).st_blocks * 512 for d, _, fs in os.walk(path) for f in fs)

def release_jar(path):
    name = os.path.basename(path)
    return (os.path.basename(os.path.dirname(path)) == "libs" and name.endswith(".jar")
            and name.startswith(modid + "-") and "smoketest" not in name)

def build_output():
    """Everything Gradle and the game wrote into the generated trees, except the release jars."""
    out = []
    def whole(path):   # one entry for a folder without a release jar, else its other contents
        if os.path.isdir(path) and not os.path.islink(path):
            if any(release_jar(os.path.join(d, f)) for d, _, fs in os.walk(path) for f in fs):
                for n in sorted(os.listdir(path)): whole(os.path.join(path, n))
                return
        elif release_jar(path): return
        out.append(path)
    for d, dirs, _ in os.walk(f"{root}/Versions"):
        for n in list(dirs):
            if n == "src": dirs.remove(n)
            elif n in (".gradle", "build", "run", "run-smoketest", "logs", "bin", "out"):
                dirs.remove(n)
                whole(os.path.join(d, n))
    return out

def passed(d):
    def text(p):
        try: return open(p, errors="replace").read()
        except OSError: return ""
    quits = re.findall(r"QUIT errors=(\d+) .*fails=(\d+)", text(d + "/out.log"))
    return (bool(quits) and quits[-1] == ("0", "0") and os.path.exists(d + "/state-after.txt")
            and not text(d + "/state-diff.txt")
            and not any(re.search(r"^FAIL", text(p), re.M) for p in glob.glob(glob.escape(d) + "/pixdiff*.txt")))

def old_runs():
    runs = {}
    for d in glob.glob(glob.escape(root) + "/tools/shots/out/*"):
        try:
            jars = open(d + "/jars.txt", errors="replace").read()
            when = os.path.getmtime(d + "/jars.txt")
        except OSError:
            continue
        version = re.search(r"^driver: .*/Versions/([^/]+)/([^/]+)/", jars, re.M)
        how = re.search(r"^script: (.*), GUISCALE=(\w+), PROVIDER=(\w+)", jars, re.M)
        if version and how:
            key = version.groups() + (os.path.basename(how.group(1)), how.group(2), how.group(3))
            runs.setdefault(key, []).append((when, d))
    out = []
    for group in runs.values():
        newest = max((w for w, d in group if passed(d)), default=None)
        if newest is not None:
            out += [d for w, d in group if w < newest and (before is None or w < before)]
    return sorted(out)

found = busy()
if found:
    sys.exit("clean: REFUSED, a build or test of this mod is running:\n" + "\n".join(found))
paths = []
for rel, pick in (("Versions", None if runs_only else build_output), ("tools/shots/out", old_runs)):
    if pick is None or not os.path.isdir(f"{root}/{rel}"): continue
    if os.path.islink(f"{root}/{rel}") or not ignored(rel):
        print(f"clean: {rel}/ left alone: it is a link, or git does not ignore it, or tracks files in it")
        continue
    paths += pick()
total = 0
for p in paths:
    n = size(p)
    total += n
    if dry: print(f"  {n / 1e6:8.1f} MB  {os.path.relpath(p, root)}")
    elif os.path.isdir(p) and not os.path.islink(p): shutil.rmtree(p)
    else: os.remove(p)
print(f"clean {mod}: {'would remove' if dry else 'removed'} {len(paths)} entries, {total / 1e6:.0f} MB")
PY
