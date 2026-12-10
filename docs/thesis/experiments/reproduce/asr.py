"""Offline ASR comparator on the synthetic WAV fixtures. No cloud transcription."""
import os
os.environ.update(USE_TF="0",USE_FLAX="0")
from pathlib import Path
import io, csv, sys, re, json, time
import numpy as np, soundfile as sf, torch
from scipy.signal import resample_poly
from transformers import WhisperProcessor,WhisperForConditionalGeneration
import requests
out=Path(sys.argv[1]);root=out/'audio'
repo='openai/whisper-tiny.en'
rev='87c7102498dcde7456f24cfd30239ca606ed9063'
# Download public inference files once. Hugging Face's HTTP metadata may be absent behind a proxy.
cache=Path(sys.argv[2])/'whisper';cache.mkdir(exist_ok=True)
for file in ['config.json','generation_config.json','model.safetensors','preprocessor_config.json','tokenizer.json','tokenizer_config.json','vocab.json','merges.txt','normalizer.json','special_tokens_map.json']:
    dest=cache/file
    if dest.exists():continue
    resp=requests.get(f'https://huggingface.co/{repo}/resolve/{rev}/{file}',stream=True,timeout=100)
    if resp.status_code==404 and file in ['special_tokens_map.json','normalizer.json','generation_config.json']:continue
    resp.raise_for_status()
    with dest.open('wb') as f:
        for block in resp.iter_content(1048576):f.write(block)
proc=WhisperProcessor.from_pretrained(cache)
net=WhisperForConditionalGeneration.from_pretrained(cache).eval()
torch.set_num_threads(2)
def tokens(t):return re.findall(r"[a-z]+(?:'[a-z]+)?",t.lower())
def distance(a,b):
    prev=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        curr=[i]
        for j,y in enumerate(b,1):curr.append(min(curr[-1]+1,prev[j]+1,prev[j-1]+(x!=y)))
        prev=curr
    return prev[-1]
with (out/'asr.csv').open('w',newline='',encoding='utf8') as fp:
    w=csv.writer(fp);w.writerow(['id','voice','condition','reference','hypothesis','errors','words','milliseconds'])
    for i,row in enumerate(csv.DictReader((root/'references.csv').open(encoding='utf-8-sig'))):
        x,rate=sf.read(root/(row['id']+'.wav'));x=resample_poly(x,16000,rate).astype('float32')
        for name in ['clean','snr5']:
            y=x if name=='clean' else x+np.random.default_rng(71+i).normal(0,np.sqrt(np.mean(x*x)/10**.5),len(x)).astype('float32')
            start=time.perf_counter();inputs=proc(y,sampling_rate=16000,return_tensors='pt')
            with torch.inference_mode():ids=net.generate(inputs.input_features,max_new_tokens=56,do_sample=False,num_beams=1)
            hyp=proc.batch_decode(ids,skip_special_tokens=True)[0].strip();ref=row['reference']
            w.writerow([row['id'],row['voice'],name,ref,hyp,distance(tokens(ref),tokens(hyp)),len(tokens(ref)),round(1000*(time.perf_counter()-start))]);fp.flush()
print('model',repo,rev,'fixtures',24,'conditions',2)
