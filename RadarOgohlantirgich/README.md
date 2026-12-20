# 📡 Radar Ogohlantirgich 1.0

O'zbekiston yo'llaridagi stasionar kameralar va radarlar haqida GPS orqali ovoz bilan ogohlantiradigan ilova.

## Yuklab olish

**[`APK/RadarOgohlantirgich-v1.0.apk`](../APK/RadarOgohlantirgich-v1.0.apk)** (560 KB). Barcha telefonlar uchun bitta fayl, Android 7.0 va undan yangi.

## Imkoniyatlar

- 🗺 OpenStreetMap xaritasi va unda kameralar: 🔵 kamera, 🔴 radar, 🟠 siz qo'shgan nuqtalar.
- 📷 **1 748 ta rasmiy kamera** ilova ichida, internetsiz ishlaydi.
- ▶️ Haydash rejimi:
  - katta spidometr;
  - oldingi kameragacha masofa;
  - ekran o'chsa ham ishlaydi.
- 🔊 Ikki bosqichli ogohlantirish:
  - shaharda 400 m va 150 m qolganda;
  - trassada (70 km/s dan tez) 700 m va 300 m qolganda.

  Faqat harakat yo'nalishidagi kameralar hisobga olinadi.
- 🚨 Tezlik chegarasini belgilasangiz, kamera yaqinida undan oshganda "Tezlikni kamaytiring!" deydi.
- ➕ Yangi kamera, radar yoki mobil postni o'zingiz qo'shasiz: ➕ tugmasi yoki xaritani bosib turish.

## Kamera bazasi

Manba: IIV Yo'l harakati xavfsizligi xizmatining rasmiy ro'yxati — ["Respublika hududida 2025-yilning yanvar oyiga qadar ishga tushirilgan onlayn rejimida ishlovchi stasionar radarlar to'g'risida ma'lumot"](https://gov.uz/uz/iiv/news/view/34435).

- Ro'yxatda 1 751 ta yozuv bor: 1 511 ta kamera va 240 ta radar.
- Koordinatasi boshqa viloyatga tushib qolgan 3 tasi olib tashlandi.
- To'liq jadval [`baza/`](baza) papkasida (CSV va JSON).

**Cheklovlar:**
- Ro'yxat 2025-yil yanvargacha.
- Mobil radarlar yo'q.
- Tezlik chegarasi va kameraning yo'nalishi ko'rsatilmagan.
- Tirbandlik ko'rsatilmaydi (buning uchun Yandex MapKit kaliti kerak).
- Ilova faqat yordamchi: doim yo'l belgilariga amal qiling.

## Ovoz

- Telefonda o'zbekcha ovoz (TTS) o'rnatilgan bo'lsa, ilova o'zbekcha gapiradi.
- Bo'lmasa ruscha gapiradi ("Внимание, впереди радар").
- Ruscha ovoz ham bo'lmasa, faqat signal chalinadi.

## O'rnatish

1. APK faylni telefonga yuklab oling va o'rnating ("Noma'lum manbalar"ga ruxsat bering).
2. Joylashuv va bildirishnoma ruxsatlarini bering.
3. ▶ **Boshlash** ni bosing.

Xarita: © OpenStreetMap hissadorlari.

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
