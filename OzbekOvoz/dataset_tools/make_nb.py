import json
cells = []
def md(s): cells.append({"cell_type": "markdown", "metadata": {}, "source": s.strip("\n")})
def code(s): cells.append({"cell_type": "code", "metadata": {}, "execution_count": None, "outputs": [], "source": s.strip("\n")})

md(r"""
# 🎙 O'zbek Ovoz — shaxsiy ovoz modelini o'qitish

Bu daftar sizning ovoz to'plamingizdan (**ovoz_dataset_v2.zip**) internetsiz ishlaydigan **Piper** ovoz modelini o'qitadi.

### Qanday ishlatiladi
1. **Runtime → Change runtime type → T4 GPU** → Save.
2. **Run all** ni bosing.
3. **Google Drive ruxsati** so'raladi — akkauntingizni tanlab **Allow / Разрешить** bosing (barcha belgilarni qoldiring).
4. Birinchi safar 4-katakda **Choose Files** chiqadi — **`ovoz_dataset_v2_1.zip`, `_2.zip`, `_3.zip`** ni birga tanlang. Ular Drive'ga saqlanadi, keyingi safar so'ralmaydi.
5. O'qitish **1 soat 50 daqiqa** ishlaydi, keyin o'zi to'xtaydi va **ozbek_ovoz_model.zip** yuklab olinadi. Har 5 daqiqada zaxira, har 10 daqiqada model nusxasi Drive'ga yoziladi.

⚠️ **Bepul Colab 90 daqiqa hech narsaga tegilmasa uzib qo'yadi.** Har ~1 soatda daftarga kirib, istalgan joyini bir marta bosing yoki sahifani aylantiring.
💾 Har 5 daqiqada Drive'ga zaxira saqlanadi. Uzilib qolsa — daftarni ochib yana **Run all** bosing: **to'xtagan joyidan davom etadi**.
📈 Har gal Run all bosganda model yana ~2 soat o'qiydi va yaxshilanadi (oldingisidan davom etadi).
""")

md("## 1. GPU borligini tekshirish")
code(r"""
import subprocess
r = subprocess.run(['nvidia-smi', '--query-gpu=name,memory.total', '--format=csv'], capture_output=True, text=True) if __import__('shutil').which('nvidia-smi') else None
if not r or r.returncode != 0:
    raise SystemExit("❌ GPU YO'Q! Runtime → Change runtime type → T4 GPU → Save, keyin yana Run all bosing.\n"
                     "Agar T4 tanlab bo'lmasa yoki 'GPU limit' chiqsa — bugungi bepul GPU tugagan, ertaga qayta urinib ko'ring.")
print(r.stdout)
print("✅ GPU bor, davom etamiz.")
""")

md("## 2. Sozlamalar (Drive ixtiyoriy)")
code(r"""
import os
DRIVE_ISHLATISH = True    # Drive'ga zaxira: uzilsa ham to'xtagan joyidan davom etadi

DRIVE_BOR = False
if DRIVE_ISHLATISH:
    try:
        from google.colab import drive
        drive.mount('/content/drive')
        DRIVE_BOR = True
    except Exception as e:
        print("Drive ulanmadi, Drive'siz davom etamiz:", e)

if DRIVE_BOR:
    NATIJA = '/content/drive/MyDrive/ozbek_ovoz_model_v2'
else:
    NATIJA = '/content/ozbek_ovoz_model_v2'
DS_PAPKA = f'{NATIJA}/dataset'      # dataset zip'lari shu yerda saqlanadi (keyingi safar qayta yuklash shart emas)
os.makedirs(DS_PAPKA, exist_ok=True)
if os.path.exists(f'{NATIJA}/last.ckpt'):
    print("↻ Oldingi o'qitish topildi — to'xtagan joyidan davom etadi.")

O_QITISH_DAQIQA = 110   # bir sessiyada o'qitish; zaxira har 5, model nusxasi har 10 daqiqada Drive'ga
EPOXALAR = 5000         # yuqori chegara; amalda vaqt to'xtatadi
BATCH = 16
OVOZ_NOMI = 'uz_UZ-ovoz-medium'
print('Natijalar papkasi:', NATIJA)
""")

md("## 3. Kerakli dasturlarni o'rnatish (~5–10 daqiqa)")
code(r"""
%%bash
set -e
apt-get -qq update > /dev/null
apt-get -qq install -y espeak-ng build-essential cmake ninja-build > /dev/null
cd /content
if [ ! -d piper1-gpl ]; then
  git clone -q https://github.com/OHF-Voice/piper1-gpl.git
  cd piper1-gpl && git checkout -q d38c23a6bfcd8f35341a01f44136883a622402bd && cd ..
fi
cd piper1-gpl
pip install -q -e '.[train]'
./build_monotonic_align.sh > /dev/null
python3 setup.py build_ext --inplace > /dev/null 2>&1
echo "✅ O'rnatildi"
espeak-ng -q -v uz --ipa=3 "O‘zbekiston, g‘alaba, ma’ruza"
""")

md("## 4. Ovoz to'plamini tayyorlash")
code(r"""
import zipfile, shutil, wave, glob
DATA = '/content/data'
ZIPLAR = sorted(glob.glob(f'{DS_PAPKA}/*.zip')) or sorted(glob.glob('/content/drive/MyDrive/ovoz_dataset_v2*.zip'))
if ZIPLAR:
    print('📦 Dataset avval saqlangan:', [os.path.basename(z) for z in ZIPLAR])
else:
    print("📂 Dataset zip fayl(lar)ini tanlang — UCHALASINI birga belgilang (ovoz_dataset_v2_1, _2, _3):")
    from google.colab import files
    up = files.upload()
    ZIPLAR = []
    for k in up.keys():
        shutil.copy('/content/' + k, f'{DS_PAPKA}/{k}')
        ZIPLAR.append(f'{DS_PAPKA}/{k}')
    if DRIVE_BOR: print("💾 Dataset Drive'ga saqlandi — keyingi safar qayta yuklash shart emas.")
shutil.rmtree(DATA, ignore_errors=True)
shutil.rmtree('/content/_ds', ignore_errors=True)
for zp in ZIPLAR:
    with zipfile.ZipFile(zp) as z: z.extractall('/content/_ds')
meta = glob.glob('/content/_ds/**/metadata.csv', recursive=True)[0]
src = os.path.dirname(meta)
shutil.move(src, DATA)

# espeak-ng tutuq belgisi ʼ ni noto'g'ri o'qiydi — ’ ga almashtiramiz (oʻ/gʻ uchun ‘)
lines = []
for line in open(f'{DATA}/metadata.csv', encoding='utf-8'):
    line = line.strip()
    if not line: continue
    uid, text = line.split('|', 1)
    text = text.replace('ʼ', '’').replace('ʻ', '‘').replace("`", "‘")
    if os.path.exists(f'{DATA}/wavs/{uid}.wav'):
        lines.append(f'{uid}|{text}')
open(f'{DATA}/metadata.csv', 'w', encoding='utf-8').write('\n'.join(lines) + '\n')
total = 0
for f in glob.glob(f'{DATA}/wavs/*.wav'):
    with wave.open(f) as w: total += w.getnframes() / w.getframerate()
print(f'✅ {len(lines)} ta gap, jami {total/60:.1f} daqiqa ovoz')
print('Namuna:', lines[0])
""")

md("## 5. Asos model (tayyor Piper checkpoint) ni yuklab olish\nMuloqot qilishni allaqachon o'rgangan model olinib, sizning ovozingizga moslanadi — bu kam ma'lumot bilan ham yaxshi natija beradi.")
code(r"""
from huggingface_hub import list_repo_files, hf_hub_download
files_ = [f for f in list_repo_files('rhasspy/piper-checkpoints', repo_type='dataset')
          if f.startswith('en/en_US/lessac/medium/') and f.endswith('.ckpt')]
print(files_)
BASE_CKPT = hf_hub_download('rhasspy/piper-checkpoints', files_[0], repo_type='dataset', local_dir='/content/base')
print('✅ Asos model:', BASE_CKPT)
""")

md("## 6. O'qitish (1 soat 50 daqiqa, o'zi to'xtaydi)\nHar 10 daqiqada necha daqiqa o'tgani va qancha qolgani yoziladi. Brauzer yorlig'ini yopmang. Tugagach 7- va 8-bo'limlar o'zi ishlaydi.")
code(r"""
import subprocess, time, glob, shutil, os, sys
ROOT = '/content/train'
os.makedirs(ROOT, exist_ok=True)
ZAXIRA = f'{NATIJA}/last.ckpt'
cmd = [sys.executable, '-m', 'piper_tts.train', 'fit',
       '--data.voice_name', OVOZ_NOMI,
       '--data.csv_path', f'{DATA}/metadata.csv',
       '--data.audio_dir', f'{DATA}/wavs',
       '--model.sample_rate', '22050',
       '--data.espeak_voice', 'uz',
       '--data.cache_dir', '/content/cache',
       '--data.config_path', f'{NATIJA}/{OVOZ_NOMI}.onnx.json',
       '--data.batch_size', str(BATCH),
       '--data.num_workers', '2',
       '--data.validation_split', '0.05',
       '--model.mos_metric', 'none',
       '--trainer.max_epochs', str(EPOXALAR),
       '--trainer.check_val_every_n_epoch', '25',
       '--trainer.enable_progress_bar', 'false',
       '--trainer.accelerator', 'gpu', '--trainer.devices', '1',
       '--trainer.default_root_dir', ROOT]
if os.path.exists(ZAXIRA):
    print('↻ Zaxiradan davom ettirilmoqda:', ZAXIRA)
    cmd += ['--ckpt_path', ZAXIRA]
else:
    cmd += ['--model.warmstart_ckpt', BASE_CKPT]

def zaxirala():
    c = sorted(glob.glob(f'{ROOT}/lightning_logs/version_*/checkpoints/last.ckpt'), key=os.path.getmtime)
    if not c: return False
    for _ in range(3):
        try:
            m1 = os.path.getmtime(c[-1])
            shutil.copy(c[-1], ZAXIRA + '.tmp')
            if os.path.getmtime(c[-1]) == m1:      # nusxa olish paytida fayl o'zgarmadi
                os.replace(ZAXIRA + '.tmp', ZAXIRA)
                return True
        except Exception as e:
            print('zaxira xatosi:', e, flush=True)
        time.sleep(5)
    return False

t0 = time.time(); last_save = time.time()
def model_nusxa():
    # Uzilib qolsa ham Drive'da ishlaydigan model bo'lishi uchun zaxiradan ONNX yasaymiz
    out = '/content/_nusxa.onnx'
    r = subprocess.run([sys.executable, '-m', 'piper_tts.train.export_onnx', '--checkpoint', ZAXIRA, '--output-file', out],
                       cwd='/content/piper1-gpl', capture_output=True)
    if r.returncode == 0 and os.path.exists(out):
        dst = f'{NATIJA}/{OVOZ_NOMI}.onnx'
        shutil.copy(out, dst + '.tmp'); os.replace(dst + '.tmp', dst)
        print("🧩 Model nusxasi Drive'ga yozildi (uzilsa ham shu ishlatiladi)", flush=True)
import threading, signal
VAQT_TUGADI = False
def soat():
    global VAQT_TUGADI
    keyingi = 600
    keyingi_z = 300
    n_z = 0
    while p.poll() is None:
        time.sleep(15)
        m = (time.time() - t0) / 60
        if m >= O_QITISH_DAQIQA:
            VAQT_TUGADI = True
            print("⏹ Vaqt tugadi — o'qitish to'xtatilmoqda, model saqlanadi…", flush=True)
            p.send_signal(signal.SIGINT)
            try: p.wait(timeout=300)
            except Exception: p.kill()
            break
        if time.time() - t0 >= keyingi:
            print(f"⏱ {m:.0f} daqiqa o'tdi, taxminan {max(0, O_QITISH_DAQIQA - m):.0f} daqiqa qoldi", flush=True)
            keyingi += 600
        if DRIVE_BOR and time.time() - t0 >= keyingi_z:
            keyingi_z += 300
            if zaxirala():
                n_z += 1
                print(f"💾 Zaxira Drive'ga saqlandi ({m:.0f} daqiqa)", flush=True)
                if n_z % 2 == 0:   # har 10 daqiqada
                    model_nusxa()
p = subprocess.Popen(cmd, cwd='/content/piper1-gpl', stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, bufsize=1)
threading.Thread(target=soat, daemon=True).start()
for line in p.stdout:
    if any(k in line for k in ('Error', 'error', 'Traceback', 'val_mel', 'Epoch', 'coverage', 'WARN')):
        print(line.rstrip())
p.wait()
if DRIVE_BOR and zaxirala(): print("💾 Oxirgi holat Drive'ga saqlandi.")
if p.returncode == 0 or VAQT_TUGADI:
    print("✅ O'qitish tugadi. Keyingi bo'limlar modelni tayyorlab yuklab beradi.")
else:
    print(f"❌ Xato bilan to'xtadi (kod {p.returncode}). Yuqoridagi xabarni yuboring.")
""")

md("## 7. Modelni ONNX formatiga o'tkazish (telefonda ishlatish uchun)")
code(r"""
import subprocess, sys, glob, os, shutil
cks = sorted(glob.glob('/content/train/lightning_logs/version_*/checkpoints/last.ckpt'), key=os.path.getmtime)[::-1]
if os.path.exists(f'{NATIJA}/last.ckpt'): cks.append(f'{NATIJA}/last.ckpt')
ONNX = f'{NATIJA}/{OVOZ_NOMI}.onnx'
for ck in cks:
    r = subprocess.run([sys.executable, '-m', 'piper_tts.train.export_onnx', '--checkpoint', ck, '--output-file', ONNX], cwd='/content/piper1-gpl')
    if r.returncode == 0: break
    print('⚠️ Bu nusxa ochilmadi, keyingisini sinayapman:', ck)
else:
    raise SystemExit('❌ Model fayli topilmadi')
print('✅ Tayyor:', ONNX, f'({os.path.getsize(ONNX)/1e6:.0f} MB)')
print('   Sozlamalar:', ONNX + '.json')
import zipfile
from google.colab import files
with zipfile.ZipFile('/content/ozbek_ovoz_model.zip', 'w') as z:
    z.write(ONNX, os.path.basename(ONNX)); z.write(ONNX + '.json', os.path.basename(ONNX) + '.json')
files.download('/content/ozbek_ovoz_model.zip')
print('⬇️ ozbek_ovoz_model.zip yuklab olinmoqda — shu faylni menga yuboring.')
""")

md("## 8. Sinab ko'rish 🎧")
code(r"""
import subprocess, sys
from IPython.display import Audio, display
MATNLAR = [
    "Assalomu alaykum! Bugun havo juda yaxshi, kayfiyatingiz ham a’lo bo‘lsin.",
    "Bu ovoz to‘liq telefonning o‘zida, internetsiz yaratildi.",
    "Siz yozgan har qanday matnni o‘zbek tilida o‘qib bera olaman.",
]
for i, t in enumerate(MATNLAR):
    out = f'/content/sinov_{i}.wav'
    subprocess.run([sys.executable, '-m', 'piper_tts', '-m', ONNX, '-c', ONNX + '.json', '-f', out, t], cwd='/content/piper1-gpl', check=True, capture_output=True)
    print(t); display(Audio(out))
""")

md(r"""
## ✅ Tayyor!
**ozbek_ovoz_model.zip** yuklab olindi (ichida `uz_UZ-ovoz-medium.onnx` va `.onnx.json`).
Agar avtomatik yuklanmasa: chapdagi 📁 belgisini bosing → `ozbek_ovoz_model.zip` → ⋮ → **Скачать / Download**.

Shu zip'ni menga yuboring — ilovaga internetsiz ovoz rejimini qo'shaman.
""")

nb = {"cells": cells, "metadata": {"accelerator": "GPU", "colab": {"provenance": [], "gpuType": "T4"},
      "kernelspec": {"display_name": "Python 3", "name": "python3"}, "language_info": {"name": "python"}},
      "nbformat": 4, "nbformat_minor": 0}
json.dump(nb, open('/home/user/model_oqitish/Ozbek_Ovoz_Model_Oqitish.ipynb', 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('ok', len(cells))
