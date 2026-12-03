"""Verify archived outputs independently of the inference stack."""
import csv
import hashlib
import json
import re
import sys
from collections import Counter
from pathlib import Path
from journal import records
from PIL import Image

root=Path(sys.argv[1]).resolve()
raw=root/"raw"
def check(condition, message):
    if not condition:raise ValueError(message)
def rows(path):
    with path.open(encoding="utf-8-sig",newline="") as stream:return list(csv.DictReader(stream))
def ensure_unique(data, cols, name):
    keys=[tuple(r[c] for c in cols) for r in data]
    check(len(set(keys))==len(keys),name+" duplicate keys")
names=["00-summary","01-cat","02-elo-kalman","03-fsrs","04-roadmap-recommendation","05-ahp","06-rag","07-speaking-feedback","08-chapter-5-results","09-limitations-and-manual-tasks"]
check(sorted(p.stem for p in root.glob("*.md"))==sorted(names),"ten thesis documents")
fixed={"cat":(160,"seed n length scenario method"),"prediction":(60,"seed task method"),"ahp":(40,"seed sigma judges"),"planning":(1152,"level initial_weak goal budget phase method"),"weekly":(480,"level goal focus minutes method"),"performance-change":(39,"series day"),"asr":(48,"id condition"),"acoustic":(72,"hz pause_ms seed noise_std"),"fsrs-probes":(4500,"seed card delay"),"fsrs-budget":(1500,"seed card method"),"fsrs-final":(1500,"seed card method"),"memory-sensitivity/equal-count":(2250,"seed card method")}
for name,(n,cols) in fixed.items():
    data=rows(raw/(name+".csv"));check(len(data)==n,name+" sample size");ensure_unique(data,cols.split(),name)
    if name=="prediction":check({int(r["seed"]) for r in data}=={107,211,307,401,503},"independent seeds")
    if name=="memory-sensitivity/equal-count":check(all(r["reviews"]=="7" and r["probe_delay"]=="14" for r in data),"matched reviews")
kb=[json.loads(line) for line in (raw/"corpus.jsonl").read_text(encoding="utf8").splitlines()]
check(Counter(r["type"] for r in kb)=={"GRAMMAR_POINT":30,"VOCABULARY":1118},"source fixture")
retrieval=[json.loads(s) for s in (raw/"retrieval.jsonl").read_text(encoding="utf8").splitlines()]
ensure_unique(retrieval,["caseId","variant"],"retrieval")
check(len(retrieval)==432 and len({x["caseId"] for x in retrieval})==76,"retrieval design")
check(all(not x["sources"] for x in retrieval if x["variant"]=="M1"),"no-source baseline")
results=json.loads((raw/"rag/results.json").read_text(encoding="utf8"))
journal=records(raw/"rag/events.jsonl")
check(len(results)==456 and sum(not x["skipped"] for x in results)==432,"generation coverage")
ensure_unique(results,["caseId","variant"],"generation")
key=lambda x:(x["caseId"],x["variant"])
check(sorted(journal,key=key)==sorted(results,key=key),"journal matches original report")
check({key(x) for x in retrieval}=={key(x) for x in results if not x["skipped"]},"retrieval/evaluation join")
index={key(x):x for x in retrieval}
ordered=lambda x:[(s["type"],s["key"]) for s in x["sources"]]
check(all(ordered(x)==ordered(index[key(x)]) for x in results if not x["skipped"]),"ordered evidence agrees across independent runs")
calibration=json.loads((raw/"admin-recall.json").read_text(encoding="utf8"))
check(sum(x["reviews"] for x in calibration["fsrsCalibration"])==calibration["simulated_reviews"]==sum(r["method"]=="FSRS" for r in rows(raw/"fsrs-events.csv")),"Admin calibration coverage")
ewma=rows(raw/"ewma-independent.csv")
ensure_unique(ewma,["skill","seed"],"paired EWMA")
check(len(ewma)==10 and len(rows(raw/"ewma-grid.csv"))==28,"symmetric tuning budgets")
check(len(rows(raw/"rag/results.csv"))==len(results),"RAG CSV")
feedback=json.loads((raw/"speaking-feedback.json").read_text(encoding="utf8"))
check(len(feedback)==24 and all(("validated" in x)!=("rejected" in x) for x in feedback),"speaking coverage")
ensure_unique(feedback,["id","task"],"speaking")
check(len(list((raw/"audio").glob("*.wav")))==24,"audio fixture")
for name,scores in [("rag",["dung_noi_dung","co_can_cu","phu_hop_trinh_do"]),("speaking",["dung_loi","cu_the","co_the_ap_dung"])]:
    form=rows(raw/"manual"/(name+".csv"));counts=Counter(row["ma"] for row in form)
    check(all(n==2 for n in counts.values()) and all(row[col]=="" for row in form for col in scores),"ungraded paired sheet")
    expected=(sum(x["split"]=="TEST" and x["error"] is None and bool((x["answer"] or "").strip()) for x in results) if name=="rag" else sum("validated" in x for x in feedback))
    check(len(counts)==expected,name+" grading coverage")
figures=list((root/"figures").glob("*.png"))
check(len(figures)>=9,"required plots")
for fig in figures:
    with Image.open(fig) as image:
        check(image.width>=1500 and min(image.info.get("dpi",(0,0)))>=299,fig.name+" resolution")
        check(image.convert("RGB").getpixel((0,0))==(255,255,255),fig.name+" background")
    with Image.open(fig) as image:
        image.verify()
for path in [*root.glob("*.md"),*(root/"reproduce").glob("*.md")]:
    source=path.read_text(encoding="utf8")
    for href in re.findall(r"!?\[[^\]\n]*\]\(([^)\n]+)\)",source):
        if href.startswith(("http:","https:","#")):continue
        target=(path.parent/href.split("#")[0]).resolve()
        if root not in target.parents and not (root.parent.parent.parent/"src").is_dir():continue
        check(target.exists(),"broken link "+path.name+" -> "+href)
    check("\ufffd" not in source and "\x00" not in source,"report encoding "+path.name)
manifest=rows(raw/"sha256-manifest.csv")
inventory={p.relative_to(root).as_posix() for p in root.rglob("*") if p.is_file() and "__pycache__" not in p.parts and p!=raw/"sha256-manifest.csv"}
check({r["file"] for r in manifest}==inventory,"manifest completeness")
for r in manifest:
    path=root/r["file"];check(path.stat().st_size==int(r["bytes"]) and hashlib.sha256(path.read_bytes()).hexdigest()==r["sha256"],"checksum "+r["file"])
print(f"PASS: {len(names)} reports, {len(figures)} high-resolution figures, {len(manifest)} fingerprints, 432 retrieval and 432 generation attempts, 24 speaking attempts. All checks passed.")
