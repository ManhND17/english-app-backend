"""Fetch public weights and a pinned llama.cpp CPU distribution into a private scratch folder."""
from pathlib import Path
import hashlib, concurrent.futures, zipfile, requests, sys
work=Path(sys.argv[1])
model_repo='Qwen/Qwen2.5-0.5B-Instruct-GGUF'
rev='9217f5db79a29953eb74d5343926648285ec7e67'
expected={'model.gguf':'74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db','llama.zip':'5d534b910f803fd5d4e137edcd58ebeb225a6b6d046ab6b3813d2c0d0ee8dcaf'}
urls={'model.gguf':f'https://huggingface.co/{model_repo}/resolve/{rev}/qwen2.5-0.5b-instruct-q4_k_m.gguf','llama.zip':'https://github.com/ggml-org/llama.cpp/releases/download/b5046/llama-b5046-bin-win-avx2-x64.zip'}
def fetch(k):
    h=hashlib.sha256()
    with requests.get(urls[k],stream=True,timeout=100) as r:
        r.raise_for_status()
        with (work/k).open('wb') as f:
            for block in r.iter_content(1024*1024):
                h.update(block);f.write(block)
    if h.hexdigest()!=expected[k]:raise ValueError('Checksum mismatch: '+k)
    print(k,h.hexdigest(),rev,flush=True)
with concurrent.futures.ThreadPoolExecutor(2) as pool:list(pool.map(fetch,urls))
zipfile.ZipFile(work/'llama.zip').extractall(work/'llama')
