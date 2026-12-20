"""Moslangan bo'laklardan LJSpeech formatidagi dataset (22050 Hz, 16-bit mono) yasash."""
import json, sys, os, subprocess, wave
import numpy as np
U = '/root/.claude/uploads/162c1be0-f3b3-5f91-8490-e37ccedee32b/'
SRC = {'b': U + '9bbdfa43-Nima_Yana_qanaqa_g_avg_o_boshlamoqchi_bu_Kamtar__xudojo_y.mp3',
       'a': U + '380cafb6-Boshim_tufroq__o_zim_tufroq__jismim_tufroq..._Hur_fikrga.mp3'}
OUT = sys.argv[1]
SR = 22050
DROP = {('b', 70), ('a', 233)}
os.makedirs(OUT + '/wavs', exist_ok=True)
def decode(p):
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', p, '-ac', '1', '-ar', str(SR), '-f', 's16le', '-'], capture_output=True).stdout
    return np.frombuffer(raw, dtype=np.int16).astype(np.float32) / 32768
best = {}
for f in ['b', 'a']:
    x = decode(SRC[f])
    for r in json.load(open(f + '_ctc.json')):
        if r.get('skip') or (f, r['n']) in DROP or r['score'] > 1.5: continue
        if r['n'] in best and best[r['n']][0] <= r['score']: continue
        seg = x[int(r['t0'] * SR):int(r['t1'] * SR)]
        best[r['n']] = (r['score'], seg, r['text'], f)
def trim(seg, lead=0.12, tail=0.25):
    h = SR // 100
    n = len(seg) // h
    db = 10 * np.log10((seg[:n * h].reshape(n, h) ** 2).mean(1) + 1e-12)
    on = np.nonzero(db > -45)[0]
    if len(on) == 0: return seg
    a = max(0, on[0] * h - int(lead * SR)); b = min(len(seg), (on[-1] + 1) * h + int(tail * SR))
    return seg[a:b]
total = 0; meta = []
for n in sorted(best):
    sc, seg, text, f = best[n]
    y = trim(seg)
    fade = SR // 200
    y = y.copy(); y[:fade] *= np.linspace(0, 1, fade); y[-fade:] *= np.linspace(1, 0, fade)
    pk = np.abs(y).max()
    if pk > 0.95: y *= 0.95 / pk
    name = f'{n:04d}'
    with wave.open(f'{OUT}/wavs/{name}.wav', 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((np.clip(y, -1, 1) * 32767).astype(np.int16).tobytes())
    meta.append(f'{name}|{text}')
    total += len(y) / SR
open(OUT + '/metadata.csv', 'w', encoding='utf-8').write('\n'.join(meta) + '\n')
nums = sorted(best)
print(f'gaplar: {len(meta)}, jami nutq: {total/60:.1f} daqiqa, o\'rtacha {total/len(meta):.2f} s')
blocks = []; s0 = nums[0]; p = nums[0]
for k in nums[1:]:
    if k != p + 1: blocks.append(f'{s0}-{p}'); s0 = k
    p = k
blocks.append(f'{s0}-{p}')
print('bor gaplar:', ', '.join(blocks))
