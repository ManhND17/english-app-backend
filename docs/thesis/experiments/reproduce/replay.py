"""Replay the offline experiment suite on Windows. Write to a new package in a fresh directory."""
import argparse
import os
import shutil
import socket
import subprocess
import sys
import tempfile
import time
import zipfile
from pathlib import Path

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    for key in ["backend","output","jdk","maven","pgbin"]:parser.add_argument("--"+key,required=True,type=Path)
    args=parser.parse_args()
    root,out,jdk,maven,pg=map(lambda x:x.resolve(),[args.backend,args.output,args.jdk,args.maven,args.pgbin])
    if out.exists():raise SystemExit("Choose a NEW output directory.")
    if any((p in out.parents or p==out) for p in [root,jdk,pg]):raise SystemExit("Use an output directory outside source and tools.")
    for port in [58943,58944,58945,58946]:
        with socket.socket() as sock:
            sock.bind(("127.0.0.1",port))
    out.mkdir(parents=True)
    rep=out/"reproduce"; raw=out/"raw";raw.mkdir();(raw/"rag").mkdir();(out/"figures").mkdir()
    source=Path(__file__).resolve().parent
    shutil.copytree(source,rep,ignore=shutil.ignore_patterns("__pycache__"))
    shutil.copyfile(source.parent/"09-limitations-and-manual-tasks.md",out/"09-limitations-and-manual-tasks.md")
    scratch=Path(tempfile.mkdtemp(prefix="nexlingo-exp-"));tree=scratch/"tree";tree.mkdir()
    print("Workspace:",scratch,flush=True)
    os.environ.update(JAVA_HOME=str(jdk),BENCH_JDK=str(jdk),PYTHONDONTWRITEBYTECODE="1",PYTHONUTF8="1")
    py=sys.executable
    def run(command,name,cwd=scratch):
        with (scratch/(name+".log")).open("ab") as log:
            subprocess.run([str(x) for x in command],cwd=cwd,stdout=log,stderr=subprocess.STDOUT,check=True)
    def python(file,args,name):
        run([py,rep/file,*args],name)
    def tests(names,log):
        run([maven,"-B","-Dcheckstyle.skip=true","-Dtest="+names,"-Dbench.out="+str(raw),"test"],log,tree)
    owned=[]
    def start(command,name):
        log=(scratch/(name+".log")).open("wb")
        try:
            child=subprocess.Popen([str(x) for x in command],cwd=scratch,stdout=log,stderr=subprocess.STDOUT,creationflags=getattr(subprocess,"CREATE_NO_WINDOW",0))
        finally:log.close()
        owned.append(child)
        return child
    def ready(port,child,timeout):
        deadline=time.monotonic()+timeout
        while time.monotonic()<deadline:
            if child.poll() is not None:raise RuntimeError("Service exited: "+str(port))
            try:
                with socket.create_connection(("127.0.0.1",port),timeout=1):return
            except OSError:time.sleep(1)
        raise TimeoutError(port)
    pg_started=False
    try:
        run(["git","-C",root,"archive","--format=zip","-o",scratch/"src.zip","ae35c4ce89b3d952ab7fbc22ea9caec899af30ec"],"archive")
        with zipfile.ZipFile(scratch/"src.zip") as archive:archive.extractall(tree)
        fixtures=raw/"fixtures";fixtures.mkdir()
        for name in ["dataset-v1.json","security-v1.json"]:shutil.copyfile(tree/"docs/ai_tutor/eval"/name,fixtures/name)
        for name in ["AdaptiveBenchTest","ChangeBenchTest","WeeklyAndMemoryTest","SpeechBenchTest"]:
            shutil.copyfile(rep/(name+".java"),tree/"src/test/java"/(name+".java"))
        tests("AdaptiveEvaluationServiceTest,RecommendationScorerTest,RoadmapRecommenderTest,FinalFeedbackServiceTest,SpeakingEvaluationTest,AudioMetricsServiceTest,TutorEvalRunnerTest","verification")
        tests("AdaptiveBenchTest","adaptive2")
        tests("WeeklyAndMemoryTest,RoadmapGenerationServiceTest","weekly")
        python("memory_sensitivity.py",[tree,raw/"memory-sensitivity",maven],"memory")
        python("java_probe.py",[tree,rep/"MatchedReviews.java","MatchedReviews",raw/"memory-sensitivity/equal-count.csv"],"matched")
        python("java_probe.py",[tree,rep/"EwmaSensitivity.java","com.example.english_app.service.assessment.cat.EwmaSensitivity",raw],"ewma")
        python("fetch_local.py",[scratch],"fetch")
        # Only public artifacts are fetched. Provider calls are bound to loopback.
        from huggingface_hub import snapshot_download
        snapshot_download("sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2",revision="86741b4e3f5cb7765a600d3a3d55a0f6a6cb443d",ignore_patterns=["onnx/*","openvino/*","*.h5","*.ot","*.msgpack"])
        run([pg/"initdb.exe","-D",scratch/"cluster","-U","fixture","-A","trust","--locale=C","-E","UTF8"],"pg-init")
        run([pg/"pg_ctl.exe","-D",scratch/"cluster","-l",scratch/"pg-runtime.log","-o","-h 127.0.0.1 -p 58943","-w","start"],"pg-start")
        pg_started=True
        python("java_probe.py",[tree,rep/"AdminRecallProbe.java","AdminRecallProbe",scratch,raw],"admin-calibration")
        for port,threads,tokens in [(58944,4,64),(58946,2,256)]:
            child=start([scratch/"llama/llama-server.exe","-m","model.gguf","--host","127.0.0.1","--port",str(port),"-c","8192","-t",str(threads),"-tb",str(threads),"-n",str(tokens),"--seed","71"],"server-"+str(port))
            ready(port,child,240)
        adapter=start([py,"-u",rep/"local_rag.py",tree,scratch],"adapter2");ready(58945,adapter,1200)
        python("export_corpus.py",[scratch,raw],"corpus")
        run(["powershell","-NoProfile","-ExecutionPolicy","Bypass","-File",rep/"speech-fixtures.ps1","-Out",raw/"audio"],"tts")
        python("asr.py",[raw,scratch],"asr")
        tests("SpeechBenchTest,ChangeBenchTest","speech2")
        python("java_probe.py",[tree,rep/"RetrievalProbe.java","com.example.english_app.service.tutor.eval.RetrievalProbe",raw/"retrieval.jsonl"],"probes2")
        python("run_rag.py",[tree,raw/"rag",maven],"rag2")
        python("repeat_numeric.py",[tree,raw,maven],"repeat")
        python("render.py",[],"plots")
        python("handoff.py",[],"plots")
    finally:
        for child in reversed(owned):
            if child.poll() is None:
                child.terminate();child.wait(timeout=30)
        if pg_started:run([pg/"pg_ctl.exe","-D",scratch/"cluster","-m","fast","-w","stop"],"pg-stop")
    python("archive_run.py",[scratch,out],"archive-results")
    python("verify.py",[out],"verify")
    print("Completed:",out,flush=True)

if __name__=="__main__":
    main()
