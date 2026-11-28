"""Run tests against a one-line break of the code, in a scratch copy under target/. Nothing is deleted."""
import pathlib
import re
import shutil
import subprocess
import sys
import tempfile

if len(sys.argv) < 5:
    sys.exit("usage: mutate.py <file> <old text> <new text> <TestClass> [more classes]")
source, old, new, tests = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4:]
original = pathlib.Path(source).read_text()
if original.count(old) != 1:
    sys.exit(f"the old text must occur exactly once in {source}, found {original.count(old)}")

pathlib.Path("target").mkdir(exist_ok=True)
copy = pathlib.Path(tempfile.mkdtemp(prefix="mutation.", dir="target"))
shutil.copy("pom.xml", copy)
shutil.copytree("src", copy / "src")

unit = [t for t in tests if not t.endswith("IT")]
integration = [t for t in tests if t.endswith("IT")]
command = ["mvn", "-B", "-f", str(copy / "pom.xml"), "clean", "verify" if integration else "test",
           "-Dtest=" + (",".join(unit) or "none"), "-Dsurefire.failIfNoSpecifiedTests=false",
           "-Dmaven.test.failure.ignore=true"]
if integration:
    command.append("-Dit.test=" + ",".join(integration))

TOTAL = re.compile(r"^\[\w+\] Tests run: (\d+), Failures: (\d+), Errors: (\d+), Skipped: (\d+)$", re.M)


def run(label):
    output = subprocess.run(command, capture_output=True, text=True).stdout
    (copy / f"{label}.log").write_text(output)
    totals = [[int(n) for n in line] for line in TOTAL.findall(output)]
    ran = sum(t[0] - t[3] for t in totals)
    failed = sum(t[1] + t[2] for t in totals)
    return ran, failed


ran, failed = run("control")
if ran == 0 or failed:
    sys.exit(f"INVALID: control ran {ran} tests with {failed} failing; see {copy}/control.log")
(copy / source).write_text(original.replace(old, new))
ran_broken, failed = run("broken")
if ran_broken == 0:
    sys.exit(f"INVALID: no tests ran with the change (compile error?); see {copy}/broken.log")
print(f"{'CAUGHT' if failed else 'SURVIVED'}: {failed} of {ran_broken} failing (control: {ran} passing); {copy}")
