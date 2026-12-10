"""Repeat the deterministic numerical experiments in an empty scratch output, then compare."""
import csv
import filecmp
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path

tree,raw,maven=Path(sys.argv[1]).resolve(),Path(sys.argv[2]).resolve(),sys.argv[3]
if (tree/".git").exists() or not (tree/"src/test/java/AdaptiveBenchTest.java").is_file():
    raise SystemExit("Expected the prepared, isolated experiment archive")
if len(sys.argv)==6 and sys.argv[4]=="--compare-existing":
    out=Path(sys.argv[5]).resolve()
    if out.parent!=tree.parent or not out.name.startswith("repeat-"):
        raise ValueError("Unexpected repeat directory")
else:
    out=Path(tempfile.mkdtemp(prefix="repeat-",dir=tree.parent))
    subprocess.run([maven,"-B","-Dcheckstyle.skip=true","-Dtest=AdaptiveBenchTest,ChangeBenchTest,WeeklyAndMemoryTest",
                    "-Dbench.out="+str(out),"test"],cwd=tree,check=True)
def static_cat(path):
    with path.open(encoding="utf8",newline="") as f:
        return [{k:v for k,v in r.items() if k!="p95ms"} for r in csv.DictReader(f)]
rows=[]
for p in sorted(out.glob("*.csv")):
    ref=raw/p.name
    if p.name=="cat.csv":
        ok=static_cat(p)==static_cat(ref)
        condition="exact textual CSV fields except machine latency p95ms"
    else:ok=filecmp.cmp(p,ref,shallow=False);condition="exact file bytes"
    rows.append({"name":p.name,"match":ok,"comparison":condition})
expected={"cat.csv","prediction.csv","tuning.csv","fsrs-events.csv","fsrs-final.csv","ahp.csv","planning.csv","performance-change.csv","weekly.csv","fsrs-budget.csv","fsrs-probes.csv"}
if {r["name"] for r in rows}!=expected or not all(r["match"] for r in rows):
    print(json.dumps(rows));raise AssertionError("Repeat differs or files missing")
(raw/"numeric-repeat.json").write_text(json.dumps(rows,indent=2)+"\n",encoding="utf8")
print("Independent rerun matched",len(rows),"datasets.")
