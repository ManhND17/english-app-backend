"""Aggregate the append-only journal. No imputation for unavailable provider outcomes."""
import csv,json,math,re,sys
from pathlib import Path
from statistics import mean
import matplotlib
matplotlib.use('Agg')
import matplotlib.pyplot as plt
from matplotlib.ticker import MaxNLocator

root=Path(__file__).resolve().parent
d=root/'runs'/sys.argv[1]
read=lambda n:json.loads((d/n).read_text('utf8'))
def write(n,x):(d/n).write_text(json.dumps(x,ensure_ascii=False,indent=2)+'\n','utf8')
def table(n,rows):
    with (d/n).open('w',encoding='utf-8-sig',newline='') as f:
        w=csv.DictWriter(f,fieldnames=list(dict.fromkeys(k for r in rows for k in r)))
        w.writeheader()
        w.writerows(rows)
def tokens(t):return re.findall(r"[a-z]+(?:'[a-z]+)?",t.lower())
def distance(a,b):
    prev=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        new=[i]
        for j,y in enumerate(b,1):new.append(min(new[-1]+1,prev[j]+1,prev[j-1]+(x!=y)))
        prev=new
    return prev[-1]
def ratio(a,b):return a/b if b else None
def percentile(a,p):return sorted(a)[math.ceil(p*len(a))-1] if a else None
rows=[json.loads(l) for l in (d/'events.jsonl').read_text('utf8').splitlines()]
assert len(set((r['task'],r['id']) for r in rows))==len(rows)
for r in rows:
    if r['status']!='valid':continue
    v=r['result']
    if r['task']=='asr':
        ref=tokens(r['reference'])
        r.update(errors=distance(ref,tokens(v['text'])),words=len(ref))
    if r['task']=='goal':
        r['goalMatch']=int(v['criteria'][0]['achieved']==bool(r['input']['expected_goal']))
    if r['task']=='feedback':r['flagged']=bool(v['grammar_errors'])
    if r['task']=='pronunciation':r['score']=v['overallScore']
table('events.csv',[{k:v for k,v in r.items() if k not in ('result','input')} for r in rows])
def summary(task,items):
    count=lambda status:sum(r['status']==status for r in items)
    attempted=[r for r in items if r['status'] not in ('blocked','skip')]
    good=[r for r in attempted if r['status']=='valid']
    times=[r['elapsed_ms'] for r in attempted]
    recalls=[r['recall5'] for r in items if 'recall5' in r]
    n=sum(r.get('cited',0) for r in items)
    c=sum(r.get('correct',0) for r in items)
    w=sum(r.get('words',0) for r in good)
    e=sum(r.get('errors',0) for r in good)
    goals=[r['goalMatch'] for r in good if 'goalMatch' in r]
    return dict(task=task,total=len(items),skip=count('skip'),blocked=count('blocked'),attempted=len(attempted),
        valid=len(good),invalid=count('invalid'),exception=count('error'),valid_rate=ratio(len(good),len(attempted)),
        error_rate=ratio(len(attempted)-len(good),len(attempted)),p50_ms=percentile(times,.50),p95_ms=percentile(times,.95),
        recall_n=len(recalls),recall5=mean(recalls) if recalls else None,citation_n=n,citation_correct=c if n else None,
        citation_precision=ratio(c,n),goal_n=len(goals),goal_accuracy=ratio(sum(goals),len(goals)),
        recognized_ref_words=w,word_errors=e if w else None,wer=ratio(e,w),
        keyword_fallback=sum(bool(r.get('keywordFallback')) for r in items),stt_fallback=sum(bool(r.get('sttFallback')) for r in items))
def pick(task):return [r for r in rows if task==r['task']]
summaries=[summary(t,pick(t)) for t in dict.fromkeys(r['task'] for r in rows)]
for c in ('clean','snr5'):
    summaries.append(summary('asr_'+c,[r for r in pick('asr') if r['id'].endswith('-'+c+'.wav')]))
write('metrics.json',summaries)
table('metrics.csv',summaries)
cases=read('inputs.json')['cases']
test=[c for c in cases if c['split']=='TEST']
planned=[len(test)-sum(c['category']=='PERSONALIZED' for c in test)*(i<4) for i in range(1,7)]
budget=[]
for full in (False,True):
    secs=sum(a['seconds'] for a in read('audio.json') if full or a['pilot'])
    t=sum(planned) if full else 6
    g=36 if full else 6
    emp=150000 if full else 5000
    costs=[t*(3000*.40+600*1.60)/1e6,emp*.02/1e6,g*(1000*1.50+600*9)/1e6,2*secs/3600]
    budget.append(dict(scope='TEST' if full else 'pilot',tutor=t,embedding_tokens=emp,speaking=g,
        audio_seconds_per_service=secs,tutor_usd=costs[0],embedding_usd=costs[1],speaking_usd=costs[2],
        azure_usd=costs[3],estimated_usd=sum(costs)))
write('estimate.json',budget)
plt.rcParams.update({'font.family':'DejaVu Sans','font.size':11,'text.color':'black','figure.facecolor':'white',
                     'axes.spines.right':False,'axes.spines.top':False,'axes.axisbelow':True})
def chart(title,labels,series,filename,note):
    fig,ax=plt.subplots(figsize=(9,4.7))
    y=list(range(len(labels)))
    left=[0]*len(labels)
    for label,values,color in series:
        ax.barh(y,values,left=left,label=label,color=color,height=.54)
        left=[a+b for a,b in zip(left,values)]
    ax.set_yticks(y,labels)
    ax.invert_yaxis()
    for i,v in enumerate(left):ax.text(v+max(left)*.022,i,str(v),va='center')
    ax.set_xlim(0,max(left)*1.15)
    ax.xaxis.set_major_locator(MaxNLocator(integer=True,nbins=7))
    ax.grid(axis='x',color='#e6e6e6')
    fig.subplots_adjust(top=.77,left=.245,right=.96,bottom=.16)
    fig.text(.035,.91,title,fontsize=15,weight='bold')
    fig.legend(loc='upper left',bbox_to_anchor=(.025,.89),ncol=3,frameon=False)
    fig.text(.035,.032,note,fontsize=9.6)
    fig.savefig(d/filename,dpi=360)
    plt.close(fig)
groups=[[r for r in rows if r['task'].startswith('M')]]+[pick(t) for t in ['asr','pronunciation','reply','goal','feedback']]
labels=['Gia sư M1–M6','Nhận dạng lời nói','Chấm phát âm','Hội thoại','Đạt mục tiêu','Phản hồi']
counts=lambda ss:[sum(r['status'] in ss for r in g) for g in groups]
chart('Trạng thái thực hiện các phép đánh giá',labels,[
    ('Bị chặn',counts(['blocked']),'#b6c4ce'),('Có lỗi hoặc sai cấu trúc',counts(['error','invalid']),'#b97449'),
    ('Hợp lệ',counts(['valid']),'#286774')],'status.png',
    'Đơn vị tính là lượt đánh giá. Không tính bước lập chỉ mục và các tổ hợp bị loại theo thiết kế.')
chart('Quy mô bộ kiểm thử gia sư theo biến thể',[f'M{i}' for i in range(1,7)],
    [('Đủ điều kiện',planned,'#437982'),('Loại theo thiết kế',[len(test)-v for v in planned],'#d1d7db')],
    'design.png','Dữ liệu TEST gồm 57 câu. Các cột biểu diễn quy mô thiết kế, không biểu diễn kết quả mô hình.')
print(d.name,len(rows),'events, blocked',sum(r['status']=='blocked' for r in rows))
