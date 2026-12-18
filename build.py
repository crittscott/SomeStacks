"""The source tree's staged runner (ADR-1 section 10).

Run from universal/:
    python build.py                  all ten versions
    python build.py 1.20.1 26.3      only the versions named
Options:
    --task TASK      the Gradle task run in each version (default: build, which compiles, checks
                     resources and makes the jars; for example --task check or --task compileJava)
    --skip-checks    leave out stage 1
    --keep-going     run stage 2 even if stage 1 fails
    --jars           list the jars each passing version made

Stage 1 runs scripts/check.py if it exists (exit code 0 means it passed).
Stage 2 runs gradlew in each version/<version>/, one after another, and prints only the first
errors of each version that fails, not the whole log. The whole log of a failed version is kept in
version/<version>/build/runner.log.

Exit code: 0 if every stage passed, 1 otherwise, 2 on a file lock (stop and ask the owner whether
Dropbox sync is off before running again).
"""

import argparse
import os
import re
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent
MAX_LINES = 12  # error lines printed per version

LOCK_PATTERNS = [
    r"being used by another process",
    r"Timeout waiting to lock",
    r"AccessDeniedException",
    r"Unable to delete (directory|file)",
    r"Could not (delete|move|rename)",
]


def number(version):
    return tuple(int(part) for part in version.split("."))


def all_versions():
    return sorted((d.name for d in (ROOT / "version").iterdir() if d.is_dir()), key=number)


def first_errors(log):
    """The lines that say what failed: compiler errors, resource-check problems, Gradle's summary."""
    lines = log.splitlines()
    picked = []
    for i, line in enumerate(lines):
        if re.search(r"\.java:\d+: error:", line):
            picked.extend(lines[i:i + 3])  # the error, the source line and the caret
        elif line.startswith("resource check:"):
            picked.append(line)
    if not picked:
        # Gradle's own explanation: the text after "* What went wrong:" up to the next "* " heading.
        for i, line in enumerate(lines):
            if line.startswith("* What went wrong:"):
                for following in lines[i + 1:]:
                    if following.startswith("* "):
                        break
                    if following.strip():
                        picked.append(following)
                break
    if not picked:
        picked = [line for line in lines if line.strip()][-MAX_LINES:]
    return picked[:MAX_LINES]


def run_checks():
    script = ROOT / "scripts" / "check.py"
    print("Stage 1: check scripts")
    if not script.exists():
        print("  skipped: scripts/check.py does not exist yet")
        return True
    result = subprocess.run([sys.executable, str(script)], cwd=ROOT, capture_output=True, text=True,
                            encoding="utf-8", errors="replace")
    if result.returncode == 0:
        print("  passed")
        return True
    print(f"  FAILED (exit code {result.returncode}):")
    output = [line for line in (result.stdout + result.stderr).splitlines() if line.strip()]
    for line in output[:MAX_LINES]:
        print("    " + line)
    if len(output) > MAX_LINES:
        print(f"    ... {len(output) - MAX_LINES} more lines")
    return False


def jars(version):
    directory = ROOT / "version" / version
    return sorted(p for p in directory.glob("*/build/libs/*.jar")
                  if p.parent.parent.parent.name != "common" and "-dev" not in p.name and "-sources" not in p.name)


def run_version(version, task):
    directory = ROOT / "version" / version
    wrapper = directory / ("gradlew.bat" if os.name == "nt" else "gradlew")
    started = time.time()
    result = subprocess.run([str(wrapper), task, "--console=plain", "--continue"], cwd=directory,
                            capture_output=True, text=True, encoding="utf-8", errors="replace")
    seconds = time.time() - started
    log = result.stdout + result.stderr
    locked = any(re.search(pattern, log) for pattern in LOCK_PATTERNS) and result.returncode != 0
    if result.returncode != 0:
        (directory / "build").mkdir(exist_ok=True)
        (directory / "build" / "runner.log").write_text(log, encoding="utf-8")
    return result.returncode == 0, locked, seconds, log


def main():
    parser = argparse.ArgumentParser(description="Runs the check scripts, then builds and checks each version.")
    parser.add_argument("versions", nargs="*", help="versions to build (default: every directory in version/)")
    parser.add_argument("--task", default="build")
    parser.add_argument("--skip-checks", action="store_true")
    parser.add_argument("--keep-going", action="store_true")
    parser.add_argument("--jars", action="store_true")
    options = parser.parse_args()

    known = all_versions()
    unknown = [v for v in options.versions if v not in known]
    if unknown:
        print(f"No such version directory: {', '.join(unknown)}. Known: {', '.join(known)}")
        return 1
    versions = sorted(options.versions, key=number) if options.versions else known

    passed = True
    if not options.skip_checks:
        passed = run_checks()
        if not passed and not options.keep_going:
            print("Stopped after stage 1. Use --keep-going to build anyway.")
            return 1

    print(f"Stage 2: gradlew {options.task} in {len(versions)} version(s)")
    for version in versions:
        ok, locked, seconds, log = run_version(version, options.task)
        print(f"  {version}: {'passed' if ok else 'FAILED'} ({seconds:.0f} s)")
        if locked:
            print("    A file was locked. Stop here and ask the owner whether Dropbox sync is off before running again.")
            for line in first_errors(log):
                print("    " + line)
            return 2
        if not ok:
            passed = False
            for line in first_errors(log):
                print("    " + line)
            print(f"    whole log: version/{version}/build/runner.log")
        elif options.jars:
            for jar in jars(version):
                print("    " + str(jar))
    print("All stages passed." if passed else "Some stages failed.")
    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main())
