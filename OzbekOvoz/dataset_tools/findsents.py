"""Audio ichida ro'yxatdagi qaysi gaplar borligini topish (greedy CTC transkripsiya + fuzzy qidiruv)."""
import sys, json, torch, torchaudio
from rapidfuzz import fuzz
sys.path.insert(0, '/tmp/claude-0/s/972536749082/scratchpad/tools')
from ctcalign import norm, load16k, emission
path = sys.argv[1]; out = sys.argv[2]
import os
cache = path + '.emis.pt'
if os.path.exists(cache): E, fps = torch.load(cache)
else:
    E, fps = emission(load16k(path)); torch.save((E, fps), cache)
D = torchaudio.pipelines.MMS_FA.get_dict(); inv = {v: k for k, v in D.items()}
ids = E.argmax(-1).tolist()
txt = []; tpos = []; prev = None
for t, i in enumerate(ids):
    if i != prev and i != 0: txt.append(inv[i]); tpos.append(t / fps)
    prev = i
T = ''.join(txt)
S = [l.strip() for l in open('/home/user/UzbekOvoz/app/src/main/assets/gaplar.txt', encoding='utf-8')]
found = []
for n, s in enumerate(S, 1):
    q = norm(s)
    if len(q) < 12: continue
    al = fuzz.partial_ratio_alignment(q, T, score_cutoff=78)
    if al: found.append(dict(n=n, score=round(al.score, 1), pos=al.dest_start, t=round(tpos[min(al.dest_start, len(tpos)-1)], 2)))
found.sort(key=lambda r: r['pos'])
# Uzun o'sib boruvchi ketma-ketlik (tartib bo'yicha) — tasodifiy mosliklarni chiqarish
import bisect
best = [1] * len(found); prv = [-1] * len(found)
for i in range(len(found)):
    for j in range(i):
        if found[j]['n'] < found[i]['n'] and found[j]['pos'] < found[i]['pos'] and best[j] + 1 > best[i]:
            best[i] = best[j] + 1; prv[i] = j
i = max(range(len(found)), key=lambda k: best[k]); seq = []
while i >= 0: seq.append(found[i]); i = prv[i]
seq = seq[::-1]
json.dump(dict(seq=seq, text_len=len(T)), open(out, 'w'))
ns = [r['n'] for r in seq]
# bloklarni ko'rsatish
blocks = []; s0 = ns[0]; p = ns[0]
for n in ns[1:]:
    if n != p + 1: blocks.append((s0, p)); s0 = n
    p = n
blocks.append((s0, p))
print(path, 'topilgan gaplar:', len(ns), 'bloklar:', blocks)
