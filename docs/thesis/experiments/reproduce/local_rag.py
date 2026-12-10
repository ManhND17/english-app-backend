"""Isolated pgvector fixture + loopback adapter for the unmodified TutorEvalLiveRunTest."""
import os
os.environ.update(USE_TF="0",USE_FLAX="0",HF_HUB_OFFLINE="1",TRANSFORMERS_OFFLINE="1")
import json, hashlib, re, sys
from pathlib import Path
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import requests, psycopg, torch
from sentence_transformers import SentenceTransformer

tree,scratch=map(Path,sys.argv[1:3])
mig=tree/'src/main/resources/db/migration'
model_id='sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2'
revision='86741b4e3f5cb7765a600d3a3d55a0f6a6cb443d'
torch.set_num_threads(3)
encoder=SentenceTransformer(model_id,revision=revision,device='cpu',local_files_only=True)
def encode(strings):
    return [v.tolist()+[0.0]*384 for v in encoder.encode(strings,normalize_embeddings=True,show_progress_bar=False)]
def corpus():
    grammar=(mig/'V90__skill_practice_foundation_and_grammar_catalog.sql').read_text(encoding='utf8').split('INSERT INTO grammar_points')[1]
    literal=r"'((?:[^']|'')*)'"
    def clean(xs):return [x.replace("''","'") for x in xs]
    rows=[]
    for match in re.finditer(r'\(\s*'+r',\s*'.join([literal]*5)+r',\s*\d+,\s*TRUE\s*\)',grammar):
        code,vi,en,level,summary=clean(match.groups())
        rows.append(('GRAMMAR_POINT',vi,level,code,f'{vi}. {en}. {summary}'))
    vocab=(mig/'V96__seed_100_topics_vocabulary.sql').read_text(encoding='utf8').split('INSERT INTO vocabulary')[1]
    seen=set()
    for match in re.finditer(r'\(\s*'+r',\s*'.join([literal]*7)+r',',vocab):
        topic,word,ipa,level,meaning,en,vi=clean(match.groups())
        if word.lower() not in seen:
            rows.append(('VOCABULARY',word,level,None,f'{word} ({ipa}). {meaning}. {en} {vi}'))
            seen.add(word.lower())
    assert len(rows)>500 and any(x[3]=='PRESENT_PERFECT' for x in rows)
    return rows

# The database must belong to the freshly created temporary cluster.
with psycopg.connect(host='127.0.0.1',port=58943,dbname='postgres',user='fixture') as db:
    actual=Path(db.execute('SHOW data_directory').fetchone()[0]).resolve()
    assert actual==(scratch/'cluster').resolve()
    if not db.execute("select to_regclass('public.kb_chunk')").fetchone()[0]:
        for t in ['users','teaching_materials','classes']:
            db.execute('CREATE TABLE '+t+' (id bigint primary key)')
        db.execute((mig/'V137__ai_tutor.sql').read_text(encoding='utf8'))
        db.execute((mig/'V138__tutor_embedding_model.sql').read_text(encoding='utf8'))
        rows=corpus()
        for offset in range(0,len(rows),32):
            batch=rows[offset:offset+32]
            vectors=encode([x[4] for x in batch])
            for i,((kind,title,level,code,content),vector) in enumerate(zip(batch,vectors),offset+1):
                db.execute("""insert into kb_chunk(source_type,source_id,ref_id,title,cefr,grammar_code,content,content_hash,embedding,embedding_model,updated_at)
                values(%s,%s,%s,%s,%s,%s,%s,%s,%s::vector,%s,now())""",(kind,i,i,title,level,code,content,hashlib.sha256(content.encode()).hexdigest(),str(vector),'openai:MiniLM-local:768'))
    print('corpus',db.execute('select source_type,count(*) from kb_chunk group by 1 order by 1').fetchall(),flush=True)
    print('postgres',db.execute('select version()').fetchone()[0],'vector',db.execute("select extversion from pg_extension where extname='vector'").fetchone()[0],flush=True)

class Adapter(BaseHTTPRequestHandler):
    def log_message(self,*args):pass
    def do_POST(self):
        data=json.loads(self.rfile.read(int(self.headers['Content-Length'])))
        if self.path.endswith('/embeddings'):
            vectors=encode(data['input'])
            body=json.dumps({'data':[{'index':i,'embedding':v} for i,v in enumerate(vectors)]}).encode()
            self.send_response(200);self.send_header('Content-Length',str(len(body)));self.end_headers();self.wfile.write(body)
        elif self.path.endswith('/chat/completions'):
            data.update(model='Qwen2.5-0.5B-Instruct-Q4_K_M',max_tokens=64,temperature=0,seed=71,cache_prompt=True)
            with requests.post('http://127.0.0.1:58944/v1/chat/completions',json=data,stream=True,timeout=85) as response:
                self.send_response(response.status_code);self.send_header('Content-Type','text/event-stream');self.end_headers()
                for line in response.iter_lines(chunk_size=1):
                    self.wfile.write(line+b'\n');self.wfile.flush()
        else:self.send_error(404)
print('READY',flush=True)
ThreadingHTTPServer(('127.0.0.1',58945),Adapter).serve_forever()
