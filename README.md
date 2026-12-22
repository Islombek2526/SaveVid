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
| Ekran Vaqti 1.1 — ilovalardan foydalanish vaqti va parolli limit | [EkranVaqti](EkranVaqti) | [`APK/EkranVaqti.apk`](APK/EkranVaqti.apk) |
| Qarz Daftari 1.0 — qarzlar, to'lovlar va eslatmalar | [QarzDaftari](QarzDaftari) | [`APK/QarzDaftari.apk`](APK/QarzDaftari.apk) |
| O'yinlar 1.1 — Yugur!, Matematik poyga, So'z topish, Xotira o'yini | [Oyinlar](Oyinlar) | [`APK/Oyinlar.apk`](APK/Oyinlar.apk) |
| O'zbek Ovoz 1.4 — matnni o'zbekcha ovozga aylantirish (internetsiz), Avto video va ElevenLabs Studiya | [OzbekOvoz](OzbekOvoz) | [`APK/OzbekOvoz_1.4.apk`](APK/OzbekOvoz_1.4.apk) |
| Telefon Tozalagich 2.0 — bir bosishda kesh va keraksiz fayllarni tozalash (🚀 vidjet) | [TelefonTozalagich](TelefonTozalagich) | [`APK/TelefonTozalagich-v2.0.apk`](APK/TelefonTozalagich-v2.0.apk) |
| Raketa Game Boost 1.0 — o'yin tezlashtirgich, FPS / ping / harorat paneli | [RaketaGameBoost](RaketaGameBoost) | [`APK/RaketaGameBoost-v1.0.apk`](APK/RaketaGameBoost-v1.0.apk) |
| Radar Ogohlantirgich 1.0 — O'zbekiston kameralari haqida ovozli ogohlantirish | [RadarOgohlantirgich](RadarOgohlantirgich) | [`APK/RadarOgohlantirgich-v1.0.apk`](APK/RadarOgohlantirgich-v1.0.apk) |
| AvtoDiag 1.2.0 — ELM327 adapter orqali avtomobil diagnostikasi va xizmat daftari (probeg, yoqilg'i, xarajatlar, hujjat muddatlari) | [AvtoDiag](AvtoDiag) | [`APK/AvtoDiag-1.2.0.apk`](APK/AvtoDiag-1.2.0.apk) |

---

# Ekran Vaqti, Qarz Daftari va O'yinlar

Shu repozitoriyda yana 3 ta Android ilova bor (manba kodi alohida papkalarda,
APK'lar `APK/` papkasida). Hammasi Kotlin'da yozilgan, internet talab qilmaydi, reklamasiz.

| Ilova | Versiya | Manba kodi | APK | Hajmi |
|---|---|---|---|---|
| ⏱ Ekran Vaqti | 1.1 | [EkranVaqti/](EkranVaqti/) | [APK/EkranVaqti.apk](APK/EkranVaqti.apk) | ~640 KB |
| 📒 Qarz Daftari | 1.0 | [QarzDaftari/](QarzDaftari/) | [APK/QarzDaftari.apk](APK/QarzDaftari.apk) | ~640 KB |
| 🎮 O'yinlar | 1.1 | [Oyinlar/](Oyinlar/) | [APK/Oyinlar.apk](APK/Oyinlar.apk) | ~645 KB |

### Qaysi APK qaysi telefon uchun?

Uchala APK ham **universal**: **Android 8.0 (Oreo) va undan yangi** barcha
telefonlarda ishlaydi (Samsung, Xiaomi/Redmi/POCO, Honor, Huawei, Realme, Oppo,
Vivo, Tecno, Infinix va boshqalar). Protsessor turi (ARM, ARM64, x86) muhim emas:
har bir ilova uchun bitta APK hamma telefonga mos.

Android versiyangizni bilish: *Sozlamalar → Telefon haqida → Android versiyasi*.

---

### ⏱ Ekran Vaqti

Qaysi ilovaga kuniga qancha vaqt sarflanayotganini kuzatadi va limit qo'yadi.

- Bugungi statistika: har bir ilova va jami ekran vaqti
- Har bir ilovaga kunlik limit: 15 daq, 30 daq, 1 soat, 2 soat, 3 soat yoki o'zingiz kiritgan vaqt
- Limit tugashiga 5 daqiqa qolganda ogohlantirish
- Limit tugasa ilova **avtomatik bloklanadi** va faqat **parol** bilan ochiladi
  (15 daq / 30 daq / 1 soat / kun oxirigacha)
- Parolni **tiklab bo'lmaydi**. 5 marta xato kiritilsa kutish vaqti boshlanadi
- Har kunlik statistika tarixi saqlanadi
- Telefon qayta yonganda kuzatuv o'zi ishga tushadi

**Kerakli ruxsatlar:** foydalanish ma'lumotlariga kirish, boshqa ilovalar ustida
ko'rsatish, batareya cheklovini o'chirish.

> **Android 13+ da "Cheklangan sozlama" xabari chiqsa:** Sozlamalar → Ilovalar →
> Ekran Vaqti → yuqori o'ngdagi ⋮ → "Cheklangan sozlamalarga ruxsat berish".
> Ilovaning o'zida "Ruxsat berilmayapti?" tugmasi ham shu yo'riqnomani ko'rsatadi.

### 📒 Qarz Daftari

Kimga qancha qarz berganingiz va kimdan qancha olganingizni yozib boradi.

- Ikki tur: "Men qarz berdim" va "Men qarz oldim"
- So'm yoki dollarda; sana, qaytarish muddati, telefon va izoh
- Qisman to'lovlar va qoldiq; qoldiq 0 bo'lsa qarz avtomatik yopiladi
- Muddati o'tgan qarzlar qizil rangda; har kuni soat 9:00 da eslatma
- Qo'ng'iroq qilish va tayyor matnli SMS eslatma
- Ism bo'yicha qidirish va ro'yxatni ulashish

### 🎮 O'yinlar

Bitta ilovada 4 ta o'yin:

- **🏃 Yugur!** — 3 yo'lakli cheksiz yugurish (o'ziga xos dizayn). Surish bilan
  yo'lak almashtirish, sakrash va egilish; tangalar yig'ish; rekord saqlanadi
- **➕ Matematik poyga** — 60 soniyada misol yechish, 3 ta daraja
- **🔤 So'z topish** — harflardan o'zbekcha so'z tuzish, 90 ta daraja
- **🧠 Xotira o'yini** — juft kartalarni topish, 4 ta daraja

---

### 📲 O'rnatish

1. Kerakli APK faylni telefoningizga yuklab oling
   (GitHub'da faylni oching → **Download raw file** tugmasini bosing).
2. Yuklangan faylni oching.
3. "Noma'lum manbalardan o'rnatish" so'ralsa, brauzer yoki fayl menejeriga ruxsat bering.
4. **O'rnatish** tugmasini bosing.
5. Play Protect ogohlantirsa: "Baribir o'rnatish" ni tanlang
   (ilova Play Market'dan emas, shu uchun ogohlantiradi).

Yangi versiyani eski versiya ustidan o'rnatish mumkin: ma'lumotlar saqlanib qoladi.

---

### 🛠 Manba kodidan yig'ish (dasturchilar uchun)

Kerak: JDK 17+, Android SDK (platform 35).

```bash
cd EkranVaqti            # yoki QarzDaftari / Oyinlar
echo "sdk.dir=/yo'l/android-sdk" > local.properties
./gradlew assembleRelease
```

**Imzo:** imzo kalitlari (`.jks`) va ularning parollari bu repozitoriyda
**yo'q**, ular ataylab GitHub'ga yuklanmagan. Imzolangan APK yig'ish uchun:
`keystore.properties.example` faylidan nusxa olib, uni `keystore.properties`
deb nomlang, kalit yo'lini va parolni yozing, kalit faylni esa `app/` papkasiga
qo'ying. `keystore.properties` bo'lmasa, imzosiz release APK yig'iladi.

> Mavjud APK'larni yangilash uchun **aynan o'sha kalit** kerak. Kalit
> yo'qolsa, telefonda eski ilovani o'chirmasdan yangisini o'rnatib bo'lmaydi.
