# Relizga tayyorlash va Play Market'ga joylash

Bu qo'llanma AvtoDiag'ni **o'z kalitingiz** bilan imzolash, AAB fayl yig'ish va Google Play'ga
joylash tartibini tushuntiradi. Hamma buyruqlar loyiha papkasida (`AvtoDiag/`) bajariladi.

## 1. Ikki xil kalit — farqini biling

| Kalit | Qayerda | Nima uchun |
|---|---|---|
| `keystore/debug.keystore` | loyiha ichida | Sinov APK'lari. Android'ning umumiy "debug" kaliti (paroli `android`). Telefoningizdagi ilova shu kalit bilan o'rnatilgan, shuning uchun yangi sinov APK eski ustidan ma'lumotlarni saqlab o'rnatiladi. **Play uchun yaroqsiz.** GitHub'dagi ochiq nusxaga qo'yilmagan: u sizdagi manba arxivida (`AvtoDiag-…-source.zip`) bor. |
| `keystore/avtodiag-release.jks` | faqat sizda | Play Market'ga yuklanadigan fayllarni imzolash. Siz yaratasiz, git'ga va boshqa odamga berilmaydi. |

## 2. Reliz kalitini yaratish (bir marta)

Android Studio: **Build → Generate Signed App Bundle or APK → Android App Bundle → Create new...**
yoki terminalda:

```bash
keytool -genkeypair -v \
  -keystore keystore/avtodiag-release.jks \
  -alias avtodiag -keyalg RSA -keysize 4096 -validity 10000
```

Keyin `keystore.properties.example` faylini `keystore.properties` nomi bilan nusxalab, parollarni yozing:

```properties
storeFile=keystore/avtodiag-release.jks
storePassword=...
keyAlias=avtodiag
keyPassword=...
```

`keystore.properties` va `*.jks` `.gitignore`'da — ular git'ga tushmaydi.

> ⚠️ **Muhim ogohlantirish.** `.jks` fayl va uning parollarini kamida ikki joyda saqlang
> (masalan, fleshka va shaxsiy bulutli xotira). Kalit yo'qolsa, Play Market'dagi ilovani **yangilab
> bo'lmaydi**. Play App Signing yoqilgan bo'lsa (yangi ilovalar uchun odatiy), yo'qolgan *yuklash kaliti*ni
> Google qo'llab-quvvatlash orqali almashtirish mumkin — lekin bu vaqt oladi va kafolatlanmagan.
> Kalitsiz yangi versiya faqat boshqa paket nomi bilan, yangi ilova sifatida chiqadi.

## 3. Versiya raqami

`app/build.gradle.kts` → `defaultConfig`:

```kotlin
versionCode = 3        // har bir yangi yuklashda +1 (Play bir xil raqamni qabul qilmaydi)
versionName = "1.2.0"  // foydalanuvchiga ko'rinadigan versiya
```

## 4. Yig'ish

```bash
./gradlew testDebugUnitTest lintDebug   # testlar va tekshiruv
./gradlew bundleRelease                 # Play uchun: app/build/outputs/bundle/release/app-release.aab
./gradlew assembleRelease               # imzolangan APK: app/build/outputs/apk/release/app-release.apk
```

Reliz yig'ilmasida R8 yoqilgan (`isMinifyEnabled = true`, `isShrinkResources = true`): kod va
ishlatilmagan resurslar qisqartiriladi (APK ~4.5 MB, sinov APK ~27 MB). Qoidalar: `app/proguard-rules.pro`.
Nomlar chalkashtirilmaydi (`-dontobfuscate`) — xato izlari o'qiladigan bo'lib qoladi, mapping fayl yuklash shart emas.

`keystore.properties` bo'lmasa, `assembleRelease` imzosiz APK beradi (`app-release-unsigned.apk`) — uni
telefonga o'rnatib bo'lmaydi.

## 5. Reliz oldidan sinov ro'yxati

Reliz APK'ni (R8 bilan) haqiqiy telefonda tekshiring — sinov APK bilan bir xil ishlashi kerak:

1. **Toza o'rnatish:** tanishuv sahifalari (3 ta) → "Avtomobil qo'shish" → garaj.
2. **Eski versiya ustidan yangilash:** barcha mashinalar, tarix, xarajatlar joyida (ma'lumotlar bazasi ko'chiriladi).
3. **Zaxira:** Sozlamalar → Zaxira nusxa yaratish → ilovani o'chirish → qayta o'rnatish → tanishuv sahifasida
   "Zaxiradan tiklash" → hammasi qaytdi, eslatmalar qayta rejalashtirildi.
4. **Til va mavzu:** o'zbek / rus / ingliz; yorug' / qorong'i / tizim — har bir bo'limda matn sig'adi.
5. **Ekran:** aylantirish (yotiq holat), kichik ekran (5"), telefon sozlamalarida eng katta shrift.
6. **Orqaga tugmasi:** har bir ekrandan to'g'ri qaytadi; tanishuv sahifasida oldingi sahifaga o'tadi.
7. **Bildirishnomalar:** Android 13+ da ruxsat so'raladi; tanlangan vaqtda eslatma keladi; "Bajarildi" va
   "Keyinroq" tugmalari ishlaydi.
8. **Adapter:** Bluetooth Classic, BLE va Wi-Fi ELM327 bilan ulanish; To'liq tekshiruv; xatolarni o'qish va
   o'chirish (tasdiqlash oynasi bilan); jonli grafik va Excel yozuvi; akkumulyator testi.
9. **Fayllar:** PDF hisobot, Excel eksport, zaxira ZIP — Telegram orqali ulashish va "Yuklanmalar"ga saqlash.
10. **Oflayn:** Internet o'chiq holda belgilar bo'yicha tekshiruv, kodlar kutubxonasi, tizimlar qo'llanmasi.

## 6. Google Play Console

1. **Ilova yaratish:** nom `AvtoDiag`, standart til — o'zbek (`uz`), "Ilova", "Bepul".
2. **Play App Signing** — yoqing (tavsiya etiladi). Birinchi AAB'ni yuklaganingizda Google imzolash kalitini
   o'zida saqlaydi, siz yuklash kaliti bilan imzolaysiz.
3. **Do'kon sahifasi (Main store listing)** — matnlar `docs/store-listing.md` da (o'zbek va rus):
   - qisqa tavsif (80 belgigacha), to'liq tavsif (4000 belgigacha);
   - **belgi 512×512 PNG:** `store/play-icon-512.png`;
   - **banner (feature graphic) 1024×500:** `store/feature-graphic-uz.png`, `store/feature-graphic-ru.png`;
   - **skrinshotlar:** telefon uchun 2–8 ta (9:16, kamida 1080×1920 tavsiya). Masalan: Garaj, Diagnostika,
     To'liq tekshiruv natijasi, Yoqilg'i statistikasi, Xarajatlar hisoboti, Eslatmalar. Skrinshotlarni telefonda
     namuna ma'lumotlar bilan oling (sinov APK → Sozlamalar → "Namuna ma'lumotlar qo'shish").
4. **Maxfiylik siyosati (Privacy policy):** Play ochiq havola talab qiladi. `docs/privacy-policy.html`
   faylini istalgan bepul joyga qo'ying (Google Sites, GitHub Pages) va havolani kiriting.
5. **Ilova ruxsatlari va kontent:**
   - *Ads:* reklama yo'q.
   - *App access:* hamma funksiyalar ro'yxatdan o'tishsiz ochiq.
   - *Content rating:* so'rovnomada "Utility/Tools", zo'ravonlik va h.k. yo'q.
   - *Target audience:* 18+ (haydovchilar uchun).
   - *Category:* Auto & Vehicles (Avtomobillar va transport).
6. **Data safety (Ma'lumotlar xavfsizligi) — tavsiya:**
   - "Ilova foydalanuvchi ma'lumotlarini yig'adimi yoki ulashadimi?" → **Yo'q.** Ilova hech qanday serverga
     ma'lumot yubormaydi; hammasi telefonda saqlanadi. PDF/Excel/ZIP faqat foydalanuvchi o'zi tanlaganda,
     o'zi tanlagan ilova orqali yuboriladi — Google qoidasiga ko'ra bu "ulashish" hisoblanmaydi.
   - Shifrlash va o'chirish so'rovi bo'limlari ham shunga mos to'ldiriladi (serverga yuborilmaydi; foydalanuvchi
     ilova ichida yoki ilovani o'chirib ma'lumotlarni o'chiradi).
   - Android'ning o'z zaxira nusxasi (`allowBackup`) foydalanuvchi telefon sozlamalarida boshqaradigan Google
     xizmati. To'ldirishdan oldin Play Console'dagi rasmiy yo'riqnomani o'qib, javoblaringizni yana bir bor tekshiring —
     shakl va qoidalar vaqti-vaqti bilan o'zgaradi.
7. **Reliz:** avval *Internal testing* (o'zingiz va 1–2 do'st) → muammo bo'lmasa *Production*.

## 7. Telefondagi sinov versiyasidan Play versiyasiga o'tish

Play'dagi ilova boshqa kalit bilan imzolangani uchun u hozirgi sinov APK ustidan o'rnatilmaydi:

1. Sinov ilovada **Sozlamalar → Zaxira nusxa yaratish** → faylni Telegram yoki "Yuklanmalar"ga saqlang.
2. Sinov ilovani o'chiring.
3. Play'dan o'rnating → tanishuv sahifasida **"Zaxiradan tiklash"**.
