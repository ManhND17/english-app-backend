"""Prepare logs and a checksum inventory for a finished run, without system properties."""
import csv
import hashlib
import json
import os
import platform
import re
import shutil
import sys
from importlib.metadata import version
from pathlib import Path
from journal import normalize


def finish(scratch, package):
    raw=package/"raw"; logs=raw/"logs"; tests=raw/"tests"
    logs.mkdir(exist_ok=True); tests.mkdir(exist_ok=True)
    names=["adaptive2","asr","fetch","verification","weekly","memory","matched","ewma","admin-calibration","repeat","repeat-recovery","speech2","probes2","adapter2","adapter2-err","rag2","rag","pg-init"]
    for name in names:
        source=scratch/(name+".log")
        if not source.is_file():continue
        contents=source.read_bytes()
        encoding="utf-16" if contents.startswith((b"\xff\xfe",b"\xfe\xff")) else "utf-8-sig"
        data=contents.decode(encoding,errors="replace")
        for path,replacement in [(str(scratch),"<SCRATCH>"),(str(package),"<PACKAGE>"),(str(Path.home()),"<USER>")]:
            for x in (path,path.replace("\\","/")):data=re.sub(re.escape(x),lambda m:replacement,data,flags=re.I)
        data=re.sub(r"(?i)(Bearer\s+)[A-Za-z0-9._-]{12,}",r"\1<REDACTED>",data)
        (logs/(name+".log")).write_text(data,encoding="utf8")
    for p in (scratch/"tree/target/surefire-reports").glob("*.txt"):
        # Surefire's three-line summaries exclude environment variables.
        body=p.read_text(encoding="utf8",errors="replace")
        line=next((s for s in body.splitlines() if s.startswith("Tests run:")),None)
        if line:(tests/p.name).write_text(line+"\n",encoding="utf8")
    normalize(raw/"rag/events.jsonl")
    meta={"backend":"ae35c4ce89b3d952ab7fbc22ea9caec899af30ec",
          "mobile":"ee63a7755a04441417270a92be0cc06eaaddc1fa","web":"ce6d99e2a594b9ff8db491ed565aae1e5f09a8f9",
          "platform":platform.platform(),"architecture":platform.machine(),"python":platform.python_version(),
          "logical_cpus":os.cpu_count(),
          "packages":{lib:version(lib) for lib in ["pandas","matplotlib","numpy","torch","sentence-transformers","transformers","psycopg","soundfile","requests","scipy","huggingface-hub"]},
          "recorded_run":{"cpu":"Intel Core i7-8850H","jdk":"21","maven":"3.9.11","postgres":"16.14","pgvector":"0.8.3","llama.cpp":"b5046 AVX2",
          "rag":{"seed":71,"temperature":0,"max_tokens":64,"context":8192,"threads":4},"speaking":{"seed":71,"temperature":0,"max_tokens":256,"context":8192,"threads":2}}}
    (raw/"environment.json").write_text(json.dumps(meta,indent=2)+"\n",encoding="utf8")
    with (raw/"sha256-manifest.csv").open("w",encoding="utf8",newline="") as h:
        w=csv.writer(h);w.writerow(["file","bytes","sha256"])
        for p in sorted(package.rglob("*")):
            if p.is_file() and p!=raw/"sha256-manifest.csv" and "__pycache__" not in p.parts:
                w.writerow([p.relative_to(package).as_posix(),p.stat().st_size,hashlib.sha256(p.read_bytes()).hexdigest()])

if __name__=="__main__":
    finish(Path(sys.argv[1]).resolve(),Path(sys.argv[2]).resolve())
