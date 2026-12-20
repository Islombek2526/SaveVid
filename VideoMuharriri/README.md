# Video muharriri

Bepul video muharriri. Android telefonda ilova sifatida, kompyuterda esa brauzerda ishlaydi.
Montaj qilish, effektlar qo'shish va eksport qilish mumkin. Ichida qurilmaning o'zida, **internetsiz**
ishlaydigan sun'iy intellekt (AI) vositalari bor. Videolaringiz hech qayerga yuborilmaydi.

**Versiya:** 1.0.0 (versionCode 1)

## Imkoniyatlar

**Montaj**
- To'rt qatorli timeline: video, ustqatlam (rasm ichida video, logo, shakl), matn, audio
- Kesish, bo'lish, nusxa olish, joyini almashtirish, bekor qilish/qaytarish (undo/redo)
- 8 xil o'tish (fade, chaqnash, siljish, zoom, parda, aylanish, xiralik), qora fondan chiqish/so'nish
- Tezlik 0.25× dan 5× gacha, stop-kadr, ovozni klipdan ajratish
- Filtrlar va rang sozlamalari (yorqinlik, kontrast, to'yinganlik, rang tusi, vinyetka va boshqalar)
- Masshtab, joylashuv, burilish, ko'zgu, Ken Burns effekti, xira fon bilan to'ldirish
- Matn shablonlari, 8 ta shrift, neon/kontur/fonli uslublar, matn animatsiyalari
- Shakllar, pastki sarlavha, xromakey (yashil yoki ko'k fonni olib tashlash)
- Audio: musiqa qo'shish, asta kirish/so'nish, shovqin filtri
- Kadr nisbatlari: 16:9, 9:16, 1:1, 4:5, 21:9
- Eksport: 480p, 720p, 1080p; 24/30/60 fps; MP4 (qo'llanmasa WebM)

**Offline AI**
- Avto-subtitr: nutqni matnga aylantiradi (Whisper tiny modeli); o'zbek, rus, ingliz, turk, qozoq tillari
- Fonni xiralashtirish, almashtirish yoki olib tashlash (MediaPipe modeli)
- Jimjit joylarni avtomatik kesish
- Uzun videoni sahnalarga bo'lish
- Kliplarni musiqa ritmiga moslash
- Avtomatik rang tuzatish
- Avto-kadrlash 9:16: odamni kadr markazida ushlab, vertikal formatga o'tkazadi

## Qaysi APK qaysi telefon uchun

| Fayl | Telefonlar | Hajmi |
|---|---|---|
| [`APK/video-muharriri-v1.0.0-universal.apk`](../APK/video-muharriri-v1.0.0-universal.apk) | **Barcha Android telefonlar** (arm64, armeabi-v7a, x86, x86_64), Android 7.0 va yangiroq | ~66 MB |

Ilovada telefon protsessoriga bog'liq kod yo'q, shuning uchun bitta umumiy (universal) APK hamma
telefonda ishlaydi. Eng yaxshi natija uchun Android 10 yoki yangiroq va "Android System WebView"
(yoki Chrome) yangilangan bo'lishi tavsiya etiladi. Bu Play Market orqali yangilanadi.

To'g'ridan-to'g'ri yuklab olish havolasi:
`https://github.com/Islombek2526/savevid/raw/main/APK/video-muharriri-v1.0.0-universal.apk`

SHA-256: `03d82f2a466f22272b74ea80d5c62f5a703a48545c6b67f49d57de2931bb24b5`

## Telefonga o'rnatish

1. Yuqoridagi havoladan APK faylini telefonga yuklab oling.
2. Yuklab olingan faylni oching (bildirishnomadan yoki "Fayllar" ilovasidagi "Download" papkasidan).
3. Telefon "Noma'lum manbalardan o'rnatish"ga ruxsat so'rasa, o'sha brauzer yoki fayl menejeri uchun
   **Ruxsat berish**ni yoqing (Sozlamalar → Xavfsizlik → Noma'lum ilovalarni o'rnatish).
4. **O'rnatish**ni bosing. Play Protect ogohlantirsa, "Baribir o'rnatish"ni tanlang. Ilova Play Market'dan
   emas, shuning uchun bu ogohlantirish oddiy holat.
5. Ilovani oching, **Fayl** tugmasi orqali video, rasm yoki musiqani tanlang.

Eksport qilingan videolar va kadrlar telefonning **Download/VideoMuharriri** papkasiga saqlanadi.

Eslatmalar:
- AI modellari APK ichida, internet kerak emas. Faqat bezak shriftlari internet bo'lganda yuklanadi;
  internetsiz oddiy shrift ishlatiladi.
- Eksport real vaqtda bo'ladi: 1 daqiqalik video taxminan 1 daqiqada tayyorlanadi. Bu vaqtda ilovani ochiq qoldiring.
- O'zbek tilida avto-subtitr aniqligi o'rtacha. Natijani tekshirib, matn ustiga bosib tuzating.

## Kompyuterda (brauzerda) ishlatish

`web/` papkasi to'liq veb-ilova. Uni istalgan oddiy HTTP server bilan oching, masalan:

```bash
cd VideoMuharriri/web
python3 -m http.server 8000
# brauzerda: http://localhost:8000
```

`index.html`ni faylga ikki marta bosib ochish ishlamaydi: AI modellari va Web Worker'lar uchun server kerak.

## Loyiha tuzilmasi

```
VideoMuharriri/
  web/                 Veb-ilova (asosiy manba kodi)
    index.html         Sahifa va dizayn
    app.js             Muharrir mantiqi (timeline, effektlar, AI, eksport)
    ai/whisper.js      Nutqni aniqlash (Web Worker)
    ai/binfetch.js     Model fayllarini base64 bo'laklardan yig'uvchi yordamchi
    ai/tf/             transformers.js va ONNX Runtime (WASM)
    ai/mp/             MediaPipe Selfie Segmentation
    ai/models/         Whisper tiny modeli
  android/             Android ilova (WebView + telefon ichidagi lokal server)
APK/                   Tayyor APK (repozitoriy ildizida, SaveVid APK'lari bilan birga)
```

## APK'ni o'zingiz qurish

Kerak: JDK 17+ va Android SDK (platform 35, build-tools 35).

```bash
cd VideoMuharriri/android
echo "sdk.dir=/yo'l/android-sdk" > local.properties
./gradlew assembleRelease
# natija: android/app/build/outputs/apk/release/
```

Imzolangan versiya uchun `android/keystore.properties` faylini yarating (u `.gitignore`da, repozitoriyga tushmaydi):

```
storeFile=/to'liq/yo'l/video-muharriri-release.jks
storePassword=...
keyAlias=videomuharriri
keyPassword=...
```

Imzo kaliti repozitoriyda **yo'q** va bo'lmasligi kerak. Yangi versiyalarni eski versiya ustidan o'rnatish
uchun aynan o'sha kalit bilan imzolash shart.

## Litsenziyalar (uchinchi tomon)

- [transformers.js](https://github.com/huggingface/transformers.js) va ONNX Runtime Web — Apache-2.0 / MIT
- [Whisper](https://github.com/openai/whisper) tiny modeli (ONNX, Xenova) — MIT / Apache-2.0
- [MediaPipe Selfie Segmentation](https://github.com/google-ai-edge/mediapipe) — Apache-2.0
