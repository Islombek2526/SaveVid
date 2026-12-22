# O'zbek Ovoz

Matnni tabiiy o'zbekcha ovozga aylantiradigan Android ilova.

**Joriy versiya: 1.4** (versionCode 5)

## Ilova nima qiladi

- **Mening ovozim (internetsiz):** sizning ovozingizda o'qitilgan Piper (VITS) modeli telefonning o'zida ishlaydi. Internet ham, API kalit ham kerak emas.
- **ElevenLabs (ixtiyoriy):** internet va o'zingizning API kalitingiz orqali bulutdagi ovozlar, emotsiya teglari, tovush effektlari va videodagi nutqni matnga aylantirish.
- **Matnni tayyorlash:** raqamlar, sanalar va foizlar so'z bilan yoziladi, oʻ/gʻ va tutuq belgisi to'g'rilanadi, lotin ↔ kirill.
- **⏸ Pauza:** matnga `[pauza]` qo'yilsa, o'sha joyda yarim soniya jimlik bo'ladi.
- **Videoga ulash:** ovoz va video uzunligi avtomatik moslashtiriladi.
- **Ovoz yozish:** yangi model o'qitish uchun o'z ovozingizdan to'plam yig'ish.
- **🤖 Avto video (1.4 da yangi):** mavzu bering, ilova YouTube/Shorts videoni 7 qadamda o'zi tayyorlaydi: yo'nalish → mavzu → ssenariy (AI) → ovoz → rasmlar (AI) → montaj + subtitr + musiqa → tayyor MP4. Formatlar:
  - bayroq viktorinasi (internetsiz ham ishlaydi);
  - "kim aybdor?" detektiv viktorinasi;
  - rasmli hikoya;
  - stickman;
  - monsterlar o'lchamini taqqoslash;
  - horror;
  - moliya.

  Aytilayotgan so'z subtitrda yashil rangda ajratiladi. Chat-bot bilan tahrirlash mumkin, masalan "3-sahnadagi rasmni almashtir, kechki manzara bo'lsin". Bunda faqat o'zgargan qism qayta tayyorlanadi.
- **🎛 Studiya (1.4 da yangi, ElevenLabs API kaliti bilan):**
  - ko'p ovozli dialog (Eleven v3);
  - tavsifdan yangi ovoz yaratish (Voice Design);
  - o'z ovozingizni bulutga klonlash (yozuvlaringizdan ham);
  - ovoz almashtirish (Voice Changer);
  - shovqinni tozalash (Voice Isolator);
  - videoni boshqa tilga dublyaj qilish;
  - musiqa yaratish (Eleven Music);
  - ovozlar kutubxonasi, jumladan o'zbekcha ovozlarni qidirish va qo'shish;
  - video yoki audiodan SRT subtitr;
  - takrorlanuvchi (loop) tovush effektlari.
- **Yangi model yuklash:** qayta o'qitilgan `.onnx` (yoki `.zip`) modelni ilovani qayta o'rnatmasdan qo'yish (Sozlama bo'limi).

## Qaysi APK qaysi telefon uchun

| Fayl | Versiya | Qaysi telefon uchun | Izoh |
|---|---|---|---|
| [`APK/OzbekOvoz_1.4.apk`](../APK/OzbekOvoz_1.4.apk) | 1.4 | Android 7.0 va yangisi, deyarli barcha telefonlar (64-bit `arm64-v8a` va 32-bit `armeabi-v7a`) | **Shuni o'rnating.** Internetsiz ovoz + Avto video + Studiya (~89 MB) |
| [`APK/OzbekOvoz_1.3.apk`](../APK/OzbekOvoz_1.3.apk) | 1.3 | Android 7.0+, arm64-v8a va armeabi-v7a | Arxiv. Avto video va Studiya bo'limlarisiz |
| [`APK/OzbekOvoz_1.2_internetsiz.apk`](../APK/OzbekOvoz_1.2_internetsiz.apk) | 1.2 | Android 7.0+, arm64-v8a va armeabi-v7a | Arxiv. "—" belgisi bilan bog'liq xatosi bor, 1.3 ga yangilang |
| [`APK/OzbekOvoz_1.1_elevenlabs.apk`](../APK/OzbekOvoz_1.1_elevenlabs.apk) | 1.1 | Android 7.0+, barcha telefonlar | Arxiv. Faqat ElevenLabs (internet + API kalit), internetsiz ovoz yo'q (~2 MB) |

x86 protsessorli telefonlar (juda kam uchraydi) internetsiz rejimni ishlata olmaydi.

## O'rnatish

1. Telefonda `OzbekOvoz_1.4.apk` faylini yuklab oling.
2. Faylni oching. "Noma'lum manbalardan o'rnatish"ga ruxsat so'ralsa, brauzer yoki fayl menejeri uchun ruxsat bering.
3. **O'rnatish** ni bosing. Eski versiya bo'lsa, uni o'chirmasdan ustidan o'rnating — tarix saqlanadi.
4. Birinchi ochilganda til fayllari bir necha soniya tayyorlanadi.

Avto video uchun ssenariy va rasmlarni bepul AI kalitsiz chizadi. Sozlamaga Google Gemini kaliti (aistudio.google.com) qo'yilsa, ssenariy sifatliroq bo'ladi. Bayroq viktorinasi esa internetsiz ovoz bilan butunlay internetsiz tayyorlanadi.

Ustidan o'rnatish faqat bir xil imzo kaliti bilan ishlaydi. Imzo kaliti bu repozitoriyda **saqlanmaydi**.

## Manba kodidan yig'ish

Kerak: JDK 17, Android SDK 34.

```bash
./gradlew assembleRelease      # APK: app/build/outputs/apk/release/
./gradlew testReleaseUnitTest  # avtomatik testlar
```

O'z imzo kalitingiz bilan imzolash uchun loyiha ildizida `keystore.properties` yarating (u `.gitignore` da, repozitoriyga tushmaydi):

```properties
storeFile=app/imzo.keystore
storePassword=...
keyAlias=...
keyPassword=...
```

Bu fayl bo'lmasa, release APK imzosiz yig'iladi.

## Tuzilishi

- `app/src/main/java/uz/ovoz/app/` — ilova kodi (`Local.java` — internetsiz ovoz, `Eleven.java` — ElevenLabs, `UzText.java` — matnni tayyorlash, `VideoMerger.java` — videoga ulash, `AutoPage.java` + `Scenario.java` + `Slides.java` + `SlideEncoder.java` — Avto video, `Ai.java` — ssenariy va rasm AI, `StudioPage.java` — ElevenLabs studiyasi)
- `app/src/main/assets/piper/` — o'qitilgan ovoz modeli va espeak-ng til ma'lumotlari
- `app/libs/` — sherpa-onnx 1.13.8 (telefonda modelni ishga tushiradi)
- `dataset_tools/` — ovoz to'plamini tayyorlash va o'qitish uchun yordamchi skriptlar
- `APK/` — tayyor o'rnatish fayllari
