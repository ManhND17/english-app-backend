"""Backend-only pilot. No Spring context, deployment access or application datasource."""
from pathlib import Path
import ast, csv, hashlib, json, os, re, secrets, shutil, socket, subprocess, sys, tempfile, zipfile
from datetime import datetime, timezone
import numpy as np
import soundfile as sf
import psycopg
from scipy.signal import resample_poly

OUT=Path(__file__).resolve().parent
ROOT=OUT.parents[3]
FIX=OUT.parent/'raw'
PG=Path(os.getenv('BENCH_PG','D:/AI_Service_runtime/mfa/Library/bin'))
JAVA=Path(os.getenv('BENCH_JDK','C:/Program Files/Java/jdk-21'))
MVN=os.getenv('BENCH_MVN') or shutil.which('mvn') or str(next((Path.home()/'.m2/wrapper/dists').rglob('mvn.cmd')))
full=sys.argv[1:]==['--full-approved']
if sys.argv[1:] and not full: raise SystemExit('Use no arguments for pilot')
run=OUT/'runs'/(datetime.now(timezone.utc).strftime('%Y%m%dT%H%M%SZ')+('-test' if full else '-pilot'))
run.mkdir(parents=True)
def write(path,x):
    path.write_text(json.dumps(x,ensure_ascii=False,indent=2)+'\n','utf8')
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def log(s):
    print(s,flush=True)
    with (run/'execution.txt').open('a',encoding='utf8') as f:f.write(datetime.now(timezone.utc).isoformat()+' '+s+'\n')
def execute(cmd,cwd,env):
    daemon=Path(cmd[0]).name=='pg_ctl.exe'
    proc=subprocess.run(list(map(str,cmd)),cwd=cwd,env=env,stdout=subprocess.DEVNULL if daemon else subprocess.PIPE,stderr=subprocess.STDOUT)
    log(Path(cmd[0]).name+' '+str(cmd[1])[:18]+' exit='+str(proc.returncode))
    for l in (proc.stdout or b'').decode('utf8','replace').splitlines():
        if re.fullmatch(r'\[INFO\] (Tests run: [0-9., :a-zA-Z_-]+|BUILD (SUCCESS|FAILURE)|Total time: [\w. ]+)',l):log(l)
        if 'ProviderPilotTest.java:' in l and '[ERROR]' in l:
            log(re.sub('[^a-zA-Z0-9.,: ]','',l.split('ProviderPilotTest.java:')[-1])[:140])
        if re.search(r'^\s*(?:Caused by: )?[\w.]+(?:Exception|Error):',l):log(re.search(r'[\w.]+(?:Exception|Error):',l)[0])
        if 'BUILD FAILURE' in l and not (run/'events.jsonl').exists():
            log('Build failed before evaluation')
    if proc.returncode:raise RuntimeError('subprocess failed, output filtered for confidentiality')
def inputs(tree,tmp):
    mig=tree/'src/main/resources/db/migration'
    ref=FIX/'audio/references.csv'
    raw=FIX/'speaking-feedback.json'
    datasets=[tree/'docs/ai_tutor/eval'/n for n in ('dataset-v1.json','security-v1.json')]
    cases=sum([json.loads(p.read_text('utf8'))['cases'] for p in datasets],[])
    vocab=tree/'docs/thesis/experiments/reproduce/local_rag.py'
    # Run just the existing deterministic SQL fixture parser. No local inference or adapter.
    fn=next(n for n in ast.parse(vocab.read_text('utf8')).body if isinstance(n,ast.FunctionDef) and n.name=='corpus')
    scope={'mig':mig,'re':re}
    exec(compile(ast.Module(body=[fn],type_ignores=[]),str(vocab),'exec'),scope)
    corpus=scope['corpus']()
    saved=[json.loads(l) for l in (FIX/'corpus.jsonl').read_text('utf8').splitlines()]
    assert [r[4] for r in corpus]==[r['content'] for r in saved]
    write(tmp/'chunks.json',corpus if full else corpus[:40])
    speech=[{k:r[k] for k in ('id','text','goal','expected_goal','injected_grammar')} for r in json.loads(raw.read_text('utf8')) if r['task']=='goal']
    assert len(speech)==12
    write(tmp/'speech.json',speech if full else [r for r in speech if r['id'] in (2,8)])
    files=[ref,raw,FIX/'corpus.jsonl',*datasets,vocab]
    audio=[]
    for i,r in enumerate(csv.DictReader(ref.open(encoding='utf-8-sig'))):
        p=ref.parent/(r['id']+'.wav')
        files.append(p)
        x,rate=sf.read(p)
        assert x.ndim==1 and len(x)>0
        x=resample_poly(x,16000,rate).astype('float32')
        for c in ['clean','snr5']:
            y=x if c=='clean' else x+np.random.default_rng(71+i).normal(0,np.sqrt(np.mean(x*x)/10**.5),len(x)).astype('float32')
            name=r['id']+'-'+c+'.wav'
            sf.write(tmp/name,y,16000,subtype='PCM_16')
            audio.append(dict(**r,file=name,condition=c,seconds=len(y)/16000,sha256=sha(tmp/name),pilot=i==0))
    assert len(audio)==48
    write(run/'audio.json',audio)
    write(tmp/'audio.json',[r for r in audio if full or r['pilot']])
    write(run/'inputs.json',{'sha256':{str(p.relative_to(tree if tree in p.parents else ROOT)):sha(p) for p in files},
         'cases':[{k:r.get(k) for k in ('id','category','split','gold')} for r in cases],
         'documents':len(corpus),'pilot_documents':40,'speech_cases':len(speech)})
    log(f'Validated {len(cases)} tutor fixtures, {len(corpus)} passages, {len(audio)} audio conditions, {len(speech)} scenarios')
    return mig
def main():
    rev=subprocess.check_output(['git','rev-parse','HEAD'],cwd=ROOT,text=True).strip()
    log('Backend '+rev+' '+('TEST' if full else 'pilot G03'))
    env={k:v for k,v in os.environ.items() if not re.match(r'(?i)^(SPRING_|PG|EVAL_|DB_|DATABASE_|JAVA_TOOL_OPTIONS|JDK_JAVA_OPTIONS|_JAVA_OPTIONS|MAVEN_OPTS)',k)}
    allow=set(re.findall(r'\$\{((?:TUTOR_|SPEAKING_|GEMINI_|AZURE_SPEECH_|OPENAI_)[A-Z0-9_]+)',(ROOT/'src/main/resources/application.yaml').read_text('utf8')))
    dot=ROOT/'.env'
    if dot.exists():
        for l in dot.read_text('utf-8-sig').splitlines():
            k,_,v=l.partition('=')
            if k.strip() in allow:env.setdefault(k.strip(),v.strip().strip("'\""))
    for k in allow:
        if k.endswith('_KEY') and re.search('example|placeholder|dummy|local-test|^test$|your[_-]|^[$<]',env.get(k,''),re.I):env.pop(k,None)
    if full:
        pilots=sorted((OUT/'runs').glob('*-pilot/events.jsonl'))
        if not pilots:raise SystemExit('Pilot required')
        prior=[json.loads(l) for l in pilots[-1].read_text('utf8').splitlines()]
        if not all(any(r['task']==task and r['status']=='valid' for r in prior)
                   for task in ('index','M1','M6','asr','pronunciation','reply','goal','feedback')):
            raise SystemExit('Latest pilot incomplete. Check credentials, provider outcomes and costs first.')
    env['JAVA_HOME']=str(JAVA)
    with tempfile.TemporaryDirectory(prefix='nlai-') as folder:
        tmp=Path(folder)
        tree=tmp/'tree'
        execute(['git','archive','--format=zip','-o',tmp/'src.zip',rev,'src','pom.xml','config','docs/ai_tutor/eval','docs/thesis/experiments/reproduce/local_rag.py'],ROOT,env)
        with zipfile.ZipFile(tmp/'src.zip') as z:z.extractall(tree)
        mig=inputs(tree,tmp)
        shutil.copyfile(OUT/'ProviderPilotTest.java',tree/'src/test/java/com/example/english_app/service/tutor/eval/ProviderPilotTest.java')
        with socket.socket() as sock:
            sock.bind(('127.0.0.1',0))
            port=sock.getsockname()[1]
        cluster=tmp/'cluster'
        pwd=secrets.token_hex(24)
        (tmp/'pw').write_text(pwd+'\n','ascii')
        execute([PG/'initdb.exe','-D',cluster,'-U','fixture','-A','scram-sha-256','--pwfile='+str(tmp/'pw'),'--locale=C','-E','UTF8'],tmp,env)
        execute([PG/'pg_ctl.exe','-D',cluster,'-l',tmp/'postgres.log','-o','-h 127.0.0.1 -p '+str(port),'-w','start'],tmp,env)
        try:
            with psycopg.connect(host='127.0.0.1',port=port,dbname='postgres',user='fixture',password=pwd,connect_timeout=8) as conn:
                if Path(conn.execute('show data_directory').fetchone()[0]).resolve()!=cluster.resolve():raise RuntimeError('wrong cluster')
                for t in ('users','teaching_materials','classes'):conn.execute('CREATE TABLE '+t+' (id bigint primary key)')
                for num in (137,138):conn.execute(next(mig.glob('V'+str(num)+'__*.sql')).read_text('utf8'))
                log('Verified private loopback PostgreSQL '+conn.execute('show server_version').fetchone()[0]+' pgvector '+conn.execute("select extversion from pg_extension where extname='vector'").fetchone()[0])
            env.update(BENCH_DIR=str(tmp),BENCH_OUT=str(run),BENCH_PASS=pwd,BENCH_PORT=str(port),BENCH_PHASE='TEST' if full else 'pilot')
            execute([MVN,'-o','-B','-Dcheckstyle.skip=true','-Dtest=ProviderPilotTest,EvalDatasetTest,EvalMetricsTest,EvalChecksTest','test'],tree,env)
        finally:execute([PG/'pg_ctl.exe','-D',cluster,'-m','fast','-w','stop'],tmp,env)
    log('Temporary cluster and build removed')
if __name__=='__main__':
    try:main()
    except Exception as ex:
        log('STOP '+type(ex).__name__)
        raise
