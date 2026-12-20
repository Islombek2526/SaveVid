# 🧹 Telefon Tozalagich 2.0

Android telefondagi keraksiz fayllarni bir bosishda tozalaydigan ilova. Uy ekranidagi 🚀 ikonka yoki vidjetni bossangiz, raketa animatsiyasi bilan tozalaydi: ilovaga kirish shart emas.

## Yuklab olish

**[`APK/TelefonTozalagich-v2.0.apk`](../APK/TelefonTozalagich-v2.0.apk)** (57 KB). Barcha telefonlar uchun bitta fayl (arm64, armv7, x86), Android 7.0 va undan yangi.

## Imkoniyatlar

- 🚀 **Bir bosishda tozalash:** uy ekranidagi "🚀 Tozalash" ikonkasi yoki raketa vidjeti. Ilova ochilmaydi, raketa uchib, qancha joy bo'shaganini ko'rsatadi.
- 🔍 **Tekshirish rejimi:** hech narsani o'chirmay, nima o'chishini ko'rsatadi.
- Tozalanadi:
  - barcha ilovalar keshi;
  - `Android/data/*/cache`;
  - o'chirilgan ilovalarning qoldiq papkalari (`Android/data`, `obb`, `media`);
  - `.thumbnails`, `LOST.DIR`, vaqtinchalik fayllar.
- Rasm, video, hujjatlar va o'rnatilgan ilovalar ma'lumotlariga tegilmaydi.

## Ikki rejim

| Rejim | Nimani tozalaydi |
|---|---|
| **Shizuku bilan (to'liq)** | Hammasini: keshlar, qoldiq papkalar, keraksiz fayllar |
| **Shizukusiz (cheklangan)** | Faqat eskizlar, LOST.DIR, vaqtinchalik fayllar |

Android 11+ oddiy ilovalarga boshqa ilovalar keshini tozalashga ruxsat bermaydi. [Shizuku](https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api) bu cheklovni kompyutersiz va root'siz chetlab o'tadi. Uni yoqish yo'riqnomasi ilovadagi "❓ Yordam" tugmasida.

## O'rnatish

1. APK faylni telefonga yuklab oling va oching.
2. "Noma'lum manbalardan o'rnatish"ga ruxsat bering. Play Protect ogohlantirsa, "Baribir o'rnatish" ni bosing.
3. Ilovani ochib, "Fayllarga kirish ruxsati" ni bering.
4. To'liq tozalash uchun Shizuku'ni o'rnating va ilovaga ruxsat bering.

## Kompyuter orqali variant

[`adb-skript/`](adb-skript) papkasida xuddi shu tozalashni kompyuterdan USB (ADB) orqali bajaradigan skriptlar bor: Windows uchun `tozalash.bat`, Linux/macOS uchun `tozalash.sh`.

## Loyihani yig'ish

Imzo kaliti bu repozitoriyda **yo'q** (maxfiy). Yig'ish uchun:

1. Imzo kalitini (`.jks`) shu papkaga qo'ying va yoniga `keystore.properties` faylini yarating:
   ```
   storeFile=kalit_nomi.jks
   storePassword=...
   keyAlias=...
   keyPassword=...
   ```
   Bu fayl bo'lmasa ham loyiha yig'iladi, faqat APK imzosiz chiqadi.
2. `local.properties` faylida Android SDK manzilini ko'rsating: `sdk.dir=/yo'l/android-sdk`
3. Yig'ing (JDK 17+ kerak):
   ```bash
   ./gradlew assembleRelease
   ```
   Tayyor APK: `app/build/outputs/apk/release/`
