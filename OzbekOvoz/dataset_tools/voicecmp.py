import sys, wave, numpy as np, torch, torchaudio
def load(p):
    w=wave.open(p); x=np.frombuffer(w.readframes(w.getnframes()),np.int16).astype(np.float32)/32768; return x,w.getframerate()
for p in sys.argv[1:]:
    x,sr=load(p); x=x[:sr*120]
    t=torch.from_numpy(x)[None]
    f0=torchaudio.functional.detect_pitch_frequency(t,sr,frame_time=0.02,win_length=30,freq_low=60,freq_high=400)[0].numpy()
    # voiced frames only: energy
    h=int(sr*0.02); n=len(x)//h; e=np.array([np.sqrt(np.mean(x[i*h:(i+1)*h]**2)+1e-9) for i in range(n)])
    m=min(len(f0),n); v=20*np.log10(e[:m])>-35
    f=f0[:m][v]
    # spectral centroid
    S=np.abs(np.fft.rfft(x[:len(x)//1024*1024].reshape(-1,1024)*np.hanning(1024),axis=1)); fr=np.fft.rfftfreq(1024,1/sr)
    c=(S*fr).sum(1)/(S.sum(1)+1e-9); c=c[S.sum(1)>np.percentile(S.sum(1),50)]
    print(f"{p:8s} F0 median {np.median(f):6.1f}Hz  IQR {np.percentile(f,25):5.0f}-{np.percentile(f,75):5.0f}  centroid {np.median(c):6.0f}Hz")
