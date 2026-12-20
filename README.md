# SaveVid

Ijtimoiy tarmoqlardagi ommaviy (public) videolarni telefon galereyasiga yuklab beruvchi Android ilova.

## Yuklab olish

APK fayllar **[APK](APK)** papkasida. Faylni oching va **Download** (⬇) tugmasini bosing.

| Fayl | Kimga |
|---|---|
| `SaveVid-…-arm64.apk` | Deyarli barcha zamonaviy telefonlar |
| `SaveVid-…-armv7-eski-telefonlar.apk` | Birinchisi o'rnatilmasa — eski telefonlar |

Talab: Android 7.0 va undan yangi.

**Asl nusxani tekshirish** — imzo barmoq izi (SHA-256):

```
51d31582a9b5eaa4aa1a34cbd7addaabf970974fe8832c05a00e03e7fbcdcaf2
```

Boshqa imzoli nusxa soxta: ilova o'zi ham buni aniqlab, ishlashdan to'xtaydi.

## Imkoniyatlar

- **Havola orqali yuklash:** YouTube, Instagram, Facebook, TikTok, OK.ru, VK, Rutube, X (Twitter), Vimeo, Dailymotion, Pinterest, Reddit, Google Drive
- **«Ulashish» menyusidan** to'g'ridan-to'g'ri SaveVid ni tanlash
- **Ichki brauzer:** saytning o'z «Yuklab olish» tugmasi orqali video, audio va rasm fayllarini saqlash
- Fayllar galereyada `Movies/SaveVid`, `Music/SaveVid`, `Pictures/SaveVid` albomlariga tushadi
- **Yuklovchini yangilash** tugmasi — saytlar o'zgarganda

Faqat ommaviy videolar yuklanadi. Pullik va DRM bilan himoyalangan servislar (Netflix va h.k.) qo'llab-quvvatlanmaydi.

## Xavfsizlik

- Imzo tekshiruvi (soxta nusxadan himoya), R8 bilan kod chalkashtirish
- Faqat HTTPS ulanishlar; zaxira nusxa (backup) o'chirilgan
- Ruxsat etilgan saytlar ro'yxati
- Brauzerda: faqat media fayllar, har yuklashdan oldin tasdiq, reklama oynalari va tashqi ilova havolalari bloklanadi

## Loyihani yig'ish

Imzo kaliti bu repozitoriyda **yo'q** (maxfiy). Yig'ish uchun:

1. `keystore/` papkasini (`savevid.jks` va `keystore.properties`) loyiha ildiziga qo'ying.
2. `local.properties` faylida Android SDK manzilini ko'rsating: `sdk.dir=/yo'l/android-sdk`
3. Yig'ing:

```bash
./gradlew assembleRelease
```

Tayyor APK: `app/build/outputs/apk/release/`

Ilova ichida ochiq kodli [yt-dlp](https://github.com/yt-dlp/yt-dlp) ([youtubedl-android](https://github.com/JunkFood02/youtubedl-android) orqali) va FFmpeg ishlatilgan.

## Shu repozitoriydagi boshqa ilovalar

| Ilova | Papka | APK |
|---|---|---|
| Video muharriri 1.0.0 — offline AI bilan video montaj | [VideoMuharriri](VideoMuharriri) | [`APK/video-muharriri-v1.0.0-universal.apk`](APK/video-muharriri-v1.0.0-universal.apk) |
