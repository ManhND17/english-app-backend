"""Run the repository's evaluation in a scratch checkout. Persist each completed case."""
from pathlib import Path
import os,sys,subprocess,shutil
from journal import normalize
tree,out,maven=Path(sys.argv[1]).resolve(),Path(sys.argv[2]).resolve(),sys.argv[3]
if (tree/'.git').exists():raise SystemExit('Use a scratch archive, not the working tree.')
normalize(out/'events.jsonl')
src=next((tree/'src/test/java').rglob('TutorEvalLiveRunTest.java'))
java=src.read_text(encoding='utf8').replace('class TutorEvalLiveRunTest','class CheckpointRagTest')
a=java.index('        int limit ='); b=java.index('        EvalReport.write(out',a)
java=java[:a]+'''        Path out=Path.of(System.getProperty("tutor.eval.out"));
        java.nio.file.Files.createDirectories(out);
        Path journal=out.resolve("events.jsonl");
        List<EvalResult> results=new java.util.ArrayList<>();
        java.util.Set<String> seen=new java.util.HashSet<>();
        if(java.nio.file.Files.exists(journal)) for(String line:java.nio.file.Files.readAllLines(journal)){
            EvalResult r=mapper.readValue(line,EvalResult.class);
            results.add(r);seen.add(r.caseId()+":"+r.variant());
        }
        // Interleave categories in TEST first, preserving fixture order inside strata.
        var groups=new java.util.LinkedHashMap<String,java.util.ArrayDeque<EvalCase>>();
        cases.stream().sorted(java.util.Comparator.comparing(c -> c.split().name())).forEach(c ->
            groups.computeIfAbsent(c.split()+":"+c.category(), k->new java.util.ArrayDeque<>()).add(c));
        while(groups.values().stream().anyMatch(q -> !q.isEmpty())) for(var q:groups.values()){
            if(q.isEmpty())continue;
            EvalCase c=q.remove();
            var remaining=variants().stream().filter(v -> !seen.contains(c.id()+":"+v)).toList();
            if(remaining.isEmpty())continue;
            runner.run(List.of(c),remaining,new TutorEvalRunner.Config(-1,Duration.ofSeconds(90)),r -> {
                try {
                    java.nio.file.Files.writeString(journal,mapper.writeValueAsString(r)+"\\n",
                        java.nio.file.StandardOpenOption.CREATE,java.nio.file.StandardOpenOption.APPEND);
                    results.add(r);
                    System.out.println("[eval] "+r.caseId()+" "+r.variant()+" "+(r.skipped()?"skipped":r.error()==null?"ok":"error"));
                }catch(Exception ex){throw new IllegalStateException(ex);}
            });
        }
'''+java[b:]
src.with_name('CheckpointRagTest.java').write_text(java,encoding='utf8')
env=dict(os.environ,JAVA_HOME=os.environ['BENCH_JDK'],EVAL_DB_URL='jdbc:postgresql://127.0.0.1:58943/postgres',EVAL_DB_USER='fixture',EVAL_DB_PASSWORD='local-test',TUTOR_OPENAI_BASE_URL='http://127.0.0.1:58945/v1',TUTOR_ANSWER_PROVIDER='OPENAI',TUTOR_EMBEDDING_PROVIDER='OPENAI',TUTOR_OPENAI_API_KEY='local-test',TUTOR_OPENAI_MODEL='Qwen2.5-0.5B-Instruct-Q4_K_M',TUTOR_OPENAI_EMBEDDING_MODEL='MiniLM-local')
subprocess.run([maven,'-B','-Dcheckstyle.skip=true','-Dtest=CheckpointRagTest','-Dtutor.eval.run=true','-Dtutor.eval.out='+str(out),'test'],cwd=tree,env=env,check=True)
