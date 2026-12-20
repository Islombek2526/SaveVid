# 🚀 Raketa Game Boost 1.0

O'yinlar uchun tezlashtirgich. O'yinni raketa animatsiyasi bilan ochadi, RAM'ni bo'shatadi, o'yin ichida FPS, ping va harorat panelini ko'rsatadi.

## Yuklab olish

**[`APK/RaketaGameBoost-v1.0.apk`](../APK/RaketaGameBoost-v1.0.apk)** (63 KB). Barcha telefonlar uchun bitta fayl, Android 7.0 va undan yangi. iQOO 11S uchun tayyorlangan, boshqa telefonlarda ham ishlaydi.

## Imkoniyatlar

- 🎮 Telefondagi o'yinlarni o'zi topadi (PUBG, Free Fire, Mobile Legends, Roblox va boshqalar). Qolganlarini qo'lda qo'shasiz.
- 🚀 O'yinni bossangiz: raketa animatsiyasi → fon ilovalari yopiladi → "1,2 GB RAM bo'shatildi" → o'yin ochiladi.
- 🏠 O'yinni bosib tursangiz, uy ekraniga 🚀 belgili yorliq qo'shiladi. Uni bosib, o'yinni tezlashtirib ochasiz.
- 📊 O'yin ichidagi suzuvchi panel:
  - FPS;
  - ping;
  - CPU va batareya harorati;
  - bo'sh RAM.

  Panelni bossangiz menyu ochiladi: RAM tozalash, "Bezovta qilmaslik", To'xtatish.
- ⚙️ Har birini sozlamalarda yoqib-o'chirsa bo'ladi:
  - fon ilovalarini yopish;
  - agressiv rejim;
  - bildirishnomalarni o'chirish;
  - Android Game Mode: Unumdorlik;
  - avto-yorqinlikni o'chirish;
  - maksimal Hz;
  - kesh tozalash.
- ♻️ O'yindan chiqqach 1 daqiqada barcha sozlamalar avvalgi holiga o'zi qaytadi.

**Cheklovlar:**
- FPS, CPU harorati, Game Mode, yorqinlik va Hz faqat [Shizuku](https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api) orqali ishlaydi.
- FPS ko'rsatkichi va maksimal Hz sozlamasi har telefonda ishlamasligi mumkin.
- Kadrlar sonini oshiradigan chip va "Monster" rejim faqat telefonning o'z game mode'ida bor. Shuning uchun iQOO game mode'ini ham yoqiq qoldiring.

## O'rnatish

1. APK faylni telefonga yuklab oling va o'rnating ("Noma'lum manbalar"ga ruxsat bering).
2. Ilovada ruxsatlarni bering: "Ustidan ko'rsatish" (FPS paneli uchun), bildirishnomalar.
3. To'liq boost uchun Shizuku'ni yoqing. Yo'riqnoma ilovadagi "❓" tugmasida.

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
