"""MMS CTC modeli bilan audioni gaplarga aniq moslash (tushib qolgan/ortiqcha gaplarni ham topadi)."""
import sys, re, json, math, wave
import numpy as np, torch, torchaudio
torch.set_num_threads(4)
B = torchaudio.pipelines.MMS_FA
D = B.get_dict()
model = B.get_model(with_star=False).eval()

def norm(s):
    s = s.lower()
    s = s.replace('gʻ', 'gh').replace('oʻ', 'o').replace('ʼ', '').replace('ʻ', '')
    s = s.replace('x', 'kh').replace('q', 'k').replace('j', 'zh').replace('ch', 'ch')
    s = re.sub(r"[^a-z ]+", ' ', s)
    return ''.join(ch for ch in s if ch in D and ch != ' ')  # bo'sh joysiz belgilar ketma-ketligi

def load16k(path):
    wf = wave.open(path); sr = wf.getframerate()
    x = np.frombuffer(wf.readframes(wf.getnframes()), dtype=np.int16).astype(np.float32) / 32768
    w = torch.from_numpy(x.copy()).unsqueeze(0)
    if sr != 16000: w = torchaudio.functional.resample(w, sr, 16000)
    return w

@torch.inference_mode()
def emission(w, chunk=20.0, ctx=2.0):
    """Kadr = 320 namuna (20 ms, 50 fps). Bo'laklar 320 ga karrali joydan boshlanadi — vaqt siljishi yo'q."""
    sr = 16000; H = 320; n = w.shape[1]
    step = int(chunk * sr) // H * H; c = int(ctx * sr) // H * H
    total = n // H
    E = None
    for s in range(0, n, step):
        a = max(0, s - c); b = min(n, s + step + c)
        e = torch.log_softmax(model(w[:, a:b])[0][0], -1)
        if E is None: E = torch.zeros(total, e.shape[1])
        i0 = (s - a) // H; f0 = s // H; f1 = min(total, (s + step) // H)
        m = min(f1 - f0, e.shape[0] - i0)
        E[f0:f0 + m] = e[i0:i0 + m]
        if m < f1 - f0: E[f0 + m:f1] = e[-1]
    return E, sr / H

def gaps_from_emission(E, fps, min_sec=0.12):
    # blank ('-'=0) ehtimoli yuqori bo'lgan uzun oraliqlar — pauza
    blank = E[:, 0].exp().numpy() > 0.97
    G = []; i = 0; T = len(blank)
    while i < T:
        if blank[i]:
            j = i
            while j < T and blank[j]: j += 1
            if (j - i) / fps >= min_sec: G.append((i, j))
            i = j
        else: i += 1
    return G

def gaps_from_energy(path, fps, T, thr=-50, min_sec=0.15):
    wf = wave.open(path); sr = wf.getframerate()
    x = np.frombuffer(wf.readframes(wf.getnframes()), dtype=np.int16).astype(np.float32) / 32768
    h = int(sr / 100); n = len(x) // h
    db = 10 * np.log10((x[:n * h].reshape(n, h) ** 2).mean(1) + 1e-12)
    sil = db < thr; G = []; i = 0
    while i < n:
        if sil[i]:
            j = i
            while j < n and sil[j]: j += 1
            if (j - i) * h / sr >= min_sec: G.append((int(i * h / sr * fps), min(T, int(j * h / sr * fps))))
            i = j
        else: i += 1
    return G

def run(path, sents, nums, maxspan=12):
    import os
    cache = path + '.emis.pt'
    if os.path.exists(cache):
        E, fps = torch.load(cache)
    else:
        w = load16k(path)
        E, fps = emission(w)
        torch.save((E, fps), cache)
    T = E.shape[0]
    G = gaps_from_energy(path, fps, T)
    # chegaralar: boshlanish, har pauzaning o'rtasi, tugash
    cuts = [0] + [ (a + b) // 2 for a, b in G if a > 0 and b < T ] + [T]
    gd = [1.0] + [ (b - a) / fps for a, b in G if a > 0 and b < T ] + [1.0]
    M = len(cuts)
    S = [sents[n - 1] for n in nums]
    tg = [torch.tensor([D[c] for c in norm(s)], dtype=torch.long) for s in S]
    INF = float('inf')
    dp = np.full((len(S) + 1, M), INF); bp = {}
    dp[0][0] = 0
    SKIP_S = 60.0     # gap audioda yo'q
    for k in range(1, len(S) + 1):
        L = len(tg[k - 1])
        pairs = []
        for a in np.nonzero(np.isfinite(dp[k - 1]))[0]:
            for b in range(a + 1, min(M, a + maxspan + 1)):
                fr = cuts[b] - cuts[a]
                if fr < L + 2: continue
                if fr / fps > 3 + L / 4: break
                pairs.append((a, b))
        if pairs:
            # partiyalab CTC
            for i0 in range(0, len(pairs), 256):
                P = pairs[i0:i0 + 256]
                lens = [cuts[b] - cuts[a] for a, b in P]
                mx = max(lens)
                x = torch.full((mx, len(P), E.shape[1]), 0.0)
                for j, (a, b) in enumerate(P): x[:lens[j], j] = E[cuts[a]:cuts[b]]
                tgt = tg[k - 1].repeat(len(P), 1)
                loss = torch.nn.functional.ctc_loss(x, tgt, torch.tensor(lens), torch.full((len(P),), L), blank=0, reduction='none', zero_infinity=True)
                for j, (a, b) in enumerate(P):
                    c = dp[k - 1][a] + float(loss[j])
                    if b != M - 1: c += 3.0 * max(0.0, 0.3 - gd[b]) * 10   # gap oxirida pauza bo'lsin
                    if c < dp[k][b]: dp[k][b] = c; bp[(k, b)] = ('s', a, float(loss[j]) / max(1, L))
        # gap tushib qolgan
        for b in np.nonzero(np.isfinite(dp[k - 1]))[0]:
            c = dp[k - 1][b] + SKIP_S
            if c < dp[k][b]: dp[k][b] = c; bp[(k, b)] = ('skip', b, 0)
    # eng yaxshi tugash: oxirgi chegarada, ortiqcha gaplar keyingi faylga qoladi
    ends = [(dp[k][M - 1] + SKIP_S * (len(S) - k), k) for k in range(1, len(S) + 1) if np.isfinite(dp[k][M - 1])]
    best_cost, K = min(ends)
    # orqaga
    res = []; b = M - 1; k = K
    while k > 0:
        typ, a, sc = bp[(k, b)]
        n = nums[k - 1]
        if typ == 's':
            res.append(dict(n=n, t0=round(cuts[a] / fps, 3), t1=round(cuts[b] / fps, 3), score=round(sc, 3), text=sents[n - 1]))
        else:
            res.append(dict(n=n, skip=True, text=sents[n - 1]))
        b = a; k -= 1
    return res[::-1], K, fps

if __name__ == '__main__':
    path, spec, out = sys.argv[1], sys.argv[2], sys.argv[3]
    nums = []
    for part in spec.split(','):
        a, b = part.split('-'); nums += list(range(int(a), int(b) + 1))
    sents = [l.strip() for l in open('/home/user/UzbekOvoz/app/src/main/assets/gaplar.txt', encoding='utf-8')]
    res, K, fps = run(path, sents, nums)
    json.dump(res, open(out, 'w'), ensure_ascii=False, indent=0)
    sc = [r['score'] for r in res if not r.get('skip')]
    print(f'{path}: topildi {len(sc)}, tushib qolgan {sum(1 for r in res if r.get("skip"))}; ball median {np.median(sc):.3f}, 90% {np.percentile(sc,90):.3f}, max {max(sc):.3f}')
