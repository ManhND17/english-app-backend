"""Repeat the two memory experiments with independent pseudorandom streams per card."""
from pathlib import Path
import os
import subprocess
import sys

tree, out, maven = Path(sys.argv[1]).resolve(), Path(sys.argv[2]).resolve(), sys.argv[3]
if (tree / ".git").exists() or out.exists() and any(out.iterdir()):
    raise SystemExit("Use a scratch archive and a fresh output directory.")
out.mkdir(parents=True, exist_ok=True)
home = Path(__file__).parent
names = []
for source, test in [("AdaptiveBenchTest", "memory"), ("WeeklyAndMemoryTest", "matchedBudget")]:
    name = source.replace("Test", "StreamTest")
    body = (home / (source + ".java")).read_text(encoding="utf8")
    body = body.replace("class " + source, "class " + name)
    body = body.replace("107,211,307,401,503", "601,709,809,907,1009")
    body = body.replace("new Random(pair)", "new SplittableRandom(pair)")
    body = body.replace("new Random(pair+99991)", "new SplittableRandom(~pair)")
    assert "new SplittableRandom(pair)" in body and "601,709" in body
    (tree / "src/test/java" / (name + ".java")).write_text(body, encoding="utf8")
    names.append(name + "#" + test)
subprocess.run([maven, "-B", "-Dcheckstyle.skip=true", "-Dtest=" + ",".join(names),
                "-Dbench.out=" + str(out), "test"], cwd=tree, check=True)
