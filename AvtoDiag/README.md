# AvtoDiag — avtomobil diagnostikasi va xizmat daftari (Android)

Bitta ilovada ikki narsa: ELM327 adapter orqali OBD-II diagnostika (Chevrolet / UzAuto Motors bloklari bilan)
va avtomobilga qarash daftari — probeg, texnik xizmat, yoqilg'i, xarajatlar, hujjat muddatlari va eslatmalar.
Hammasi oflayn: ma'lumotlar faqat telefonda saqlanadi, serverga hech narsa yuborilmaydi.

> **GitHub'da** bu loyiha SaveVid repozitoriyining `AvtoDiag/` papkasida turadi — Android Studio'da aynan shu papkani oching.
> Tayyor APK o'sha repozitoriyning `APK/` papkasida: Android 8.0 va undan yangi barcha telefonlar uchun bitta universal fayl.

> **Ilova nomi:** `AvtoDiag`. O'zgartirish uchun `tools/gen_strings.py` dagi `app_name` qatorini tahrirlang va
> skriptni ishga tushiring. Paket nomi: `uz.avtodiag.obd` (`app/build.gradle.kts` → `applicationId`).
> Matnlar `tools/gen_strings.py` va `tools/strings/*.py` dan yaratiladi (uz/ru/en) — `strings.xml` ni qo'lda tahrirlamang.

## Ochish va yig'ish
1. Android Studio (eng so'nggi versiya) → **Open** → `AvtoDiag` papkasi.
2. Gradle sinxronlashuvi tugagach: **Run ▶** yoki `./gradlew assembleDebug`.
   Sinov APK `keystore/debug.keystore` bilan imzolanadi — telefondagi avvalgi versiya ustidan ma'lumotlar saqlangan holda o'rnatiladi.
   Bu fayl bo'lmasa (GitHub'dagi ochiq nusxada u yo'q), kompyuterning o'z debug kaliti ishlatiladi: bunday APK
   boshqa kalit bilan o'rnatilgan ilova ustidan o'rnatilmaydi.
3. Testlar: `./gradlew testDebugUnitTest`, tekshiruv: `./gradlew lintDebug`.
4. `mipmap/ic_launcher not found` kabi g'alati resurs xatosi chiqsa — Gradle keshi buzilgan:
   `./gradlew clean assembleDebug --no-build-cache`.
5. Play Market uchun reliz (o'z kalitingiz, AAB, do'kon sahifasi): **[docs/RELEASE.md](docs/RELEASE.md)**.

Sinov (debug) yig'ilmasida Sozlamalar oxirida "Namuna ma'lumotlar qo'shish" tugmasi bor (2 ta avtomobil,
3 oylik yoqilg'i, xizmatlar, xarajatlar, eslatmalar) — skrinshot va sinov uchun. Reliz yig'ilmasida u ko'rinmaydi.

| Komponent | Versiya |
|---|---|
| Gradle / AGP | 9.9.4 / 9.5.3 (AGP ichki Kotlin) |
| Kotlin | 2.4.21 (Hilt 2.61 hali 2.5 metadata'ni o'qimaydi) |
| compileSdk / targetSdk / minSdk | 37.2 / 37 / 26 |
| Compose BOM | 2026.12.00, Material 3 |
| Hilt, Room, DataStore | 2.61, 2.8.5, 1.3.0 |

## Bo'limlar (pastki panel)
| Bo'lim | Nima bor |
|---|---|
| **Garaj** | Avtomobillar (marka, model, yil, raqam, rasm, yoqilg'i turi, ikkinchi yoqilg'i — gaz), joriy probeg, yaqin muddatlar, oylik xarajat, tezkor tugmalar (quyish, xizmat, xarajat). |
| **Diagnostika** | Adapter bilan: to'liq tekshiruv, xato kodlari, datchiklar va grafiklar, bloklar, probeg/VIN, yoritish, akkumulyator testi, sarf. Adaptersiz: belgilar bo'yicha tekshiruv, kodlar kutubxonasi, tizimlar qo'llanmasi. |
| **Xizmat** | 16 xil ish (moy, filtrlar, tormoz, svecha, tasma...), tarix, probeg va sana bo'yicha keyingi muddat, oraliqlarni sozlash. |
| **Xarajatlar** | Yoqilg'i (benzin/metan/propan alohida sarf, 1 km narxi, grafiklar) va 13 turdagi boshqa xarajat, oylik byudjet, PDF/Excel hisobot. |
| **Eslatmalar** | OSAGO, KASKO, texosmotr, guvohnoma, ishonchnoma, tonirovka, gaz ballon, mavsumiy shinalar, xizmat va takrorlanadigan to'lovlar; sana va/yoki probeg bo'yicha bildirishnoma. |

**Sozlamalar (⚙):** til (o'zbek/rus/ingliz/tizim), mavzu (yorug'/qorong'i/tizim), bildirishnomalar vaqti va kanallari,
shina mavsumi sanalari, valyuta (so'm), adapter sozlamalari, zaxira nusxa, maxfiylik siyosati, ilova haqida.

**Zaxira nusxa:** `AvtoDiag_backup_YYYY-MM-DD.zip` — barcha jadvallar, sozlamalar, rasmlar va format versiyasi.
Tiklashdan oldin ogohlantirish va joriy ma'lumotlarning avtomatik nusxasi olinadi; buzilgan fayl ilovani
to'xtatmaydi; tiklangach eslatmalar qayta rejalashtiriladi. Oxirgi nusxa 30 kundan eski bo'lsa — eslatma.

## 1.2.0 versiyada yangi
- Ilova bo'limlarga ajratildi; garaj, xizmat, yoqilg'i, xarajatlar va eslatmalar qo'shildi.
- Diagnostika: belgilar bo'yicha tekshiruv (17 ta belgi, savollar, sabablar tartibi, tekshirish usuli va asboblar),
  10 ta tizim qo'llanmasi, xato kodlari kutubxonasi (qidiruv, P/B/C/U filtri, sevimlilar), akkumulyator va generator
  testi, jonli grafiklar va Excel'ga yozish, to'liq tekshiruvda silindrlar bo'yicha troit hisoblagichlari (Mode 06),
  xavfli kodlarda "Haydashni to'xtating" ogohlantirishi.
- Tanishuv sahifalari, ishga tushish ekrani (splash), yangi belgi (mavzuli belgi bilan), zaxira nusxa, kengaytirilgan sozlamalar.

## Diagnostika imkoniyatlari
- **Belgilar bo'yicha tekshiruv (adaptersiz):** 17 ta belgi (o't olmaydi, troit, qizib ketish, ko'p yoqilg'i,
  tutun, tormoz, korobka...), aniqlovchi savollar (Ha/Yo'q/Bilmayman), sabablar ehtimoli bo'yicha tartib ("yuqori /
  o'rtacha / past" — taxmin, tasdiqlangan tashxis emas), tekshirish usuli, asboblar va ilovadagi keyingi qadam.
  Natija saqlanadi. Mantiq: `obd/Symptoms.kt` (unit testlar bilan).
- **Tizimlar qo'llanmasi:** 10 ta tizim — qanday ishlaydi, nosozlik belgilari, ko'p uchraydigan sabablar, tekshirish.
- **Xato kodlari kutubxonasi:** 140+ kod (SAE ma'nosi), qidiruv, P/B/C/U filtri, sevimlilar; manba belgisi
  (standart / ishlab chiqaruvchiga xos / ro'yxatda yo'q) — ro'yxatda bo'lmagan kodga ma'no to'qilmaydi.
- **Akkumulyator va generator testi:** tinch holat, o't oldirish paytidagi pasayish, salt yurish va yuklama
  kuchlanishi; umumiy me'yorlar bilan baho, ishonch darajasi va avvalgi natija bilan solishtirish.
- **Jonli grafiklar:** datchikni bosing — 5 daqiqalik grafik (pauza, min/max/o'rtacha); yozib olish va Excel ulashish.

- **Umumiy tekshiruv (bir tugma):** akkumulyator, dvigatel xatolari (+ "nima qilish kerak" maslahati),
  texosmotr tayyorligi, 15 soniyalik salt yurish o'lchovi va me'yorlar bilan solishtirish, forsunka/zaslonka/
  havo so'rilishi tahlili (STFT+LTFT, MAF, salt yurish barqarorligi, O2), ixtiyoriy 2500 ayl/min sinovi,
  boshqa bloklar, probeg, VIN. PDF ulashish.
- **Xato kodlari bo'yicha maslahat ("Nima qilish kerak"):** har bir xato kartasida kod ma'nosi, nosozlik turi
  (FTB, SAE J2012) va maslahat. Spark va boshqa UzAuto modellarida uchraydigan 55 ta guruh: VVT/faza (P0010–P0025),
  kislorod datchigi va isitgichi, aralashma kambag'al/boy (P0171/P0172), forsunka zanjiri, o't olmaslik
  (P0300–P0308), detonatsiya, CKP/CMP, katushka, EGR, katalizator, EVAP, termostat, qizib ketish, ventilyator,
  yoqilg'i nasosi, drossel va pedal (P2100–P2138), salt yurish, kuchlanish, ECM, VIN yozilmagan (P0630),
  5 V tayanch zanjiri, korobka datchiklari/solenoidlari, ABS g'ildirak datchiklari (C0035–C0051), SRS (B00xx),
  CAN aloqa (U0001–U04xx). Ma'nolar SAE standarti bo'yicha; ishlab chiqaruvchiga xos P1xxx kodlarga maslahat
  berilmaydi, GM'ga xos C/B kodlar ehtiyotkor tilda yozilgan (`obd/DtcAdvice.kt`, `obd/DtcDescriptions.kt`).
- **Aloqa uzilsa yoki blok javob bermasa:** chala natija "xato yo'q" deb ko'rsatilmaydi, tarixga va PDF ga
  yozilmaydi. Dvigatel bloki xato kodlari so'roviga javob bermasa (kalit o'chiq, shina xatosi) — "natija
  noma'lum" deyiladi. ELM327 javobi kechiksa yoki buyruq bekor qilinsa, adapter `>` belgisi bo'yicha qayta
  sinxronlanadi — kechikkan javob keyingi buyruq javobiga aralashib ketmaydi.
- **Real vaqt ko'rsatkichlari yonida me'yor:** har bir PID ostida me'yoriy oraliq, sharoit (qizigan/salt yurish)
  va holat rangi. Me'yorlar umumiy servis oraliqlari; MAF dvigatel hajmiga moslashadi.
- **Xatolarni o'chirish tekshiruvi:** o'chirishdan keyin qayta o'qiladi; `7F 04 22` (dvigatel ishlab turibdi)
  alohida aytiladi; bloklarda `7F xx 78` (kutish) holati hisobga olinadi.
- **Tarix mashinalar bo'yicha guruhlangan:** ulanishda VIN bo'yicha mashina aniqlanadi; yangi bo'lsa yoki VIN
  berilmasa — "Bu qaysi mashina?" so'raladi, javob berilmasa yangi guruh yaratiladi. Guruhni qayta nomlash,
  o'chirish, tekshiruvni boshqa guruhga ko'chirish mumkin.
- **3 xil ulanish:** Bluetooth Classic (SPP `00001101-…`), Bluetooth LE (FFF0/FFE0/18F0/Veepeak servislari
  avtomatik aniqlanadi), Wi-Fi TCP (`192.168.0.10:35000`, soket Wi-Fi tarmog'iga bog'lanadi —
  aks holda Android trafikni mobil internetga yuboradi).
- **Ishga tushirish:** `ATZ, ATE0, ATL0, ATS0, ATH0, ATSP0`, so'ng `0100` bilan protokol qidirish,
  `ATDPN/ATDP/ATRV`.
- **Javoblarni parse qilish** (`elm/ElmResponseParser.kt`): `>` gacha kutish, timeout,
  `SEARCHING...`, `NO DATA`, `STOPPED`, `UNABLE TO CONNECT`, `?`, `CAN ERROR`, `BUS ERROR`,
  `BUFFER FULL`, `ERRxx` va h.k.; CAN ko'p kadrli (ISO-TP) va K-line ko'p qatorli javoblar.
- **Dvigatel:** saqlangan/kutilayotgan/doimiy xatolar (03/07/0A), o'chirish (04),
  MIL holati, freeze frame (02), VIN (0902), 27 ta jonli datchik (faqat qo'llab-quvvatlanganlari).
- **Bloklar (UzAuto):** Cobalt, Nexia 3, Spark, Gentra/Lacetti, Malibu 1/2, Captiva, Tracker 1/2,
  Orlando, Onix, Equinox, Damas/Labo + universal UDS skan. Har bir blok uchun GMLAN `A9 81`,
  UDS `19 02` va KWP2000 `18` ketma-ket sinab ko'riladi; o'chirish ham shu protokolda.
  "Qo'lda blok" — TX/RX ID'larni o'zingiz kiritasiz.
- **Probeg tekshiruvi (burilganini avtomatik aniqlash):** bir nechta mustaqil manba avtomatik o'qiladi
  va solishtiriladi:
  - `01A6` — dvigatel blokidagi probeg (asosan 2019+ avtomobillar) ↔ paneldagi probeg (foydalanuvchi kiritadi);
  - shu VIN uchun avvalgi tekshiruvlar (Room'da saqlanadi) — probeg kamaygan bo'lsa, jiddiy belgi;
  - `0908/090B` — ishga tushirishlar soni → har bir ishga tushirishga km (odatda 5–20);
  - `017F` — dvigatel soatlari → o'rtacha tezlik (10 km/soatdan past bo'lsa, shubhali);
  - `0131/014E/0130` — xatolar yaqinda o'chirilganmi.
  Natija: "Belgilar topilmadi / Shubhali / Burilgan bo'lishi ehtimoli yuqori / Ma'lumot yetarli emas",
  har bir sababi bilan. Tahlil mantig'i: `obd/OdometerAnalyzer.kt` (unit testlar bilan).
- **VIN va proshivka tekshiruvi:** har bir blokdan VIN o'qiladi (OBD `0902`, UDS `22F190`, GMLAN `1A90`)
  va asosiy VIN bilan solishtiriladi — boshqa VIN yoki bo'sh VIN bo'lsa, blok boshqa avtomobildan
  olib qo'yilgan bo'lishi mumkin. Proshivka: CALID (`0904`), CVN (`0906`), blok nomi (`090A`), UDS dastur
  raqamlari (F187/F188/F189/F191/F195), GM raqamlari (`1AC1`, `1ACB`). Natija VIN bo'yicha saqlanadi;
  keyingi tekshiruvda CVN o'zgargan bo'lsa (CALID o'sha-o'sha) — chip-tyuning belgisi sifatida ko'rsatiladi.
- **Sekin GMLAN — magnitola va kuzov (OBDLink MX+, tajriba):** STN chip `STI`/`STDI` bilan aniqlanadi,
  `STP51` (SW-CAN 33.3 kbit/s, 11-bit ISO 15765) rejimiga o'tiladi, `0x240–0x25F` manzillari `3E` bilan
  qidiriladi; topilgan bloklardan xatolar (GMLAN `A9`) va identifikatsiya o'qiladi. Qaysi blok magnitola
  ekani manzilga qarab taxmin qilinmaydi — saqlagichni chiqarib qayta qidirish usuli tavsiya etiladi.
- **Yoritish (lampalar):** uch bo'lim. *Xatolar* — kuzov bloki va asboblar panelidagi xatolar, nosozlik turi
  bayti (FTB, SAE J2012) bo'yicha tushuntirish ("zanjir uzilgan", "tok kam" va h.k.). *Sinov* — UDS `2F`
  (yoki qo'lda kiritilgan buyruqlar) orqali lampani 1–10 soniya yoqish; oxirida boshqaruv albatta blokka
  qaytariladi (`2F DID 00`, `1001`), bekor qilinganda ham. SRS/ABS/dvigatel bloklari ro'yxatga kiritilmagan.
  Tayyor buyruqlar yo'q — ular xizmat qo'llanmasidan olinadi. *Yo'riqnoma* — Spark va ELM327 o'qiy olmaydigan
  modellar uchun multimetr bilan tekshirish tartibi va kuchlanishni o'lchash (`ATRV`).
- **Texosmotrga tayyorlik:** `0101` monitorlari (katalizator, EVAP, O2 datchigi, EGR…), benzin va dizel uchun.
- **Yoqilg'i sarfi:** L/100 km, L/soat, safar hisoblagichi va narxi (so'mda). Uchta usul: `015E` → MAF →
  MAP+aylanish (dvigatel hajmi bilan). Benzin, dizel, **propan** va **metan** (m³).
- **Yoqilg'i qancha km ga yetadi:** "Yoqilg'i sarfi" ekranining tepasida. Qoldiq bak datchigidan (`012F`,
  benzin/dizel) yoki — datchik bo'lmasa va gazda — "To'liq to'ldirdim"/"Quydim" dan keyin sarflanganini ayirib
  hisoblanadi. O'rtacha sarf oxirgi ~500 km bo'yicha (DataStore'da saqlanadi). Bak/ballon hajmi Sozlamalarda.
- **Avtomatik ulanish:** Sozlamalarda yoqilsa, ilova ochilganda oxirgi adapterga ulanadi va uzilsa 3 marta
  qayta urinadi.
- **PDF hisobot:** bosh sahifadagi "To'liq hisobot" — to'liq skan va A4 PDF (avtomobil, xatolar, freeze frame,
  texosmotr, probeg tahlili), Telegram/WhatsApp/email orqali ulashish. Tarixdagi har bir skanni ham PDF qilib ulashish mumkin.
- **Tarix** (Room), **sozlamalar** (DataStore), **terminal** (xom AT/OBD buyruqlar + jurnal).
- **Tillar:** o'zbek (lotin, standart), rus, ingliz — ilova ichida almashtiriladi
  (Android 13+ da tizim sozlamalarida ham).

## Tuzilma
```
app/src/main/java/uz/avtodiag/obd/
├── transport/   BluetoothClassic, BLE, Wi-Fi transportlari
├── elm/         Elm327 (buyruq navbati, ">" kutish) va javob parseri
├── obd/         PID'lar, DTC dekoderi va kutubxonasi, belgilar, akkumulyator testi, ObdService
├── modules/     UzAuto profillari va ModuleScanner (ABS/SRS/TCM/BCM…)
├── connection/  ConnectionManager — yagona ulanish holati
├── data/        Room (ma'lumotlar bazasi v5), DataStore (sozlamalar)
├── care/        Garaj, xizmat, yoqilg'i, xarajat, eslatmalar, zaxira, eksport (data/logic/ui/notify)
└── ui/          Diagnostika ekranlari va ildiz navigatsiya
docs/            RELEASE.md, store-listing.md, privacy-policy.(md|html)
store/           Play belgisi 512×512 va bannerlar 1024×500
keystore/        debug.keystore (faqat sinov uchun; GitHub'dagi ochiq nusxada yo'q)
```

## Muhim cheklovlar (halol)
- **Blok manzillari tekshirilmagan.** `modules/VehicleProfiles.kt` dagi CAN ID'lar GM Global A/B
  arxitekturasining odatiy qiymatlari (masalan ABS `243→643`, SRS `247→647`, BCM `241→641`).
  Har bir model/yil uchun real avtomobilda tekshirish kerak. Terminal jurnali bunga yordam beradi.
- Faqat **HS-CAN 500 kbit/s, 11-bit** (ELM protokol 6) bloklar. Past tezlikli GMLAN (33.3 kbit/s,
  1-pin) va K-line'dagi bloklar (eski Lacetti ABS/SRS, Damas) oddiy ELM327 bilan o'qilmaydi.
- `ATFCSH/ATFCSD/ATFCSM` (ISO-TP flow control) ELM v1.4+ talab qiladi; ba'zi arzon klonlar
  bularni qo'llamaydi — unda ko'p kadrli javoblar kesilishi mumkin.
- Ilova faqat o'qish va xatolarni o'chirishni bajaradi (kodlash/adaptatsiya yo'q). Probeg faqat o'qiladi —
  uni o'zgartirish funksiyasi yo'q va qo'shilmaydi.
- **Proshivka solishtiruvi oldingi tekshiruvga asoslanadi.** Birinchi tekshiruv faqat namuna sifatida
  saqlanadi. CALID o'zgarishi rasmiy diler yangilanishi ham bo'lishi mumkin. GMLAN `$90/$C1/$CB`
  identifikatorlari va ko'p bloklarning VIN saqlashi real avtomobilda tekshirilmagan; eski bloklar
  VIN'ni umuman saqlamasligi mumkin (bu nosozlik emas).
- **Lampa xatolari Global A modellarida (Spark, Cobalt, Nexia 3, Gentra…) ko'rinmaydi:** kuzov bloki sekin
  GMLAN (SW-CAN, 1-kontakt) shinasida, ELM327 uni qo'llab-quvvatlamaydi. GM lampa kodlarining qaysi lampaga
  tegishliligi jadvali yo'q (ishlab chiqaruvchiga xos) — faqat standart FTB tushuntiriladi.
- **SW-CAN real adapterda sinalmagan.** `STP51` va `STCSWM2` STN hujjatlariga asoslangan; adapter rad
  etsa, ilova buni aytadi. Proshivka yozish (flash) va asboblar paneliga ma'lumot yuborish ataylab qo'shilmagan.
- **Probeg tahlili ehtimoliy, isbot emas.** Ba'zi avtomobillarda `01A6` panel qiymatini takrorlaydi
  (unda bu solishtiruv mustaqil bo'lmaydi); bloklar almashtirilgan bo'lishi mumkin. UzAuto'ning
  Global A modellarida (Cobalt, Nexia 3, Spark, Gentra) `01A6` bo'lmasa kerak — u holda faqat bilvosita
  belgilar va panel qiymati bilan tarix solishtiriladi. Asboblar paneli/BCM ichidagi asl probegni o'qish
  uchun GM'ning maxsus identifikatorlari kerak — ular taxmin qilinmagan, real avtomobilda topilishi kerak.
- Gaz (metan/propan) sarfi havo sarfidan taxminiy hisoblanadi (±10–15%).
- **Xato kodlari maslahatlari umumiy.** Ular sababni qidirish tartibini beradi, aniq tashxis emas. Spark 1.25
  dvigatelining o'ziga xos jihatlari (MAF yoki MAP, tasma yoki zanjir) tekshirilmagani uchun maslahatlar
  "MAF bo'lsa", "tasma yoki zanjir" kabi umumiy yozilgan.
- Real adapter va avtomobilda hali sinovdan o'tkazilmagan; ekranlar emulyatorda ko'rib chiqilmagan. Unit testlar
  parser, tahlil mantig'i, ELM327 qayta sinxronlanishi, ma'lumotlar bazasi ko'chirilishi, zaxira nusxa, hisob-kitoblar
  va uch tildagi matnlar mosligini tekshiradi.
- **Belgilar bo'yicha tekshiruv va tizimlar qo'llanmasi umumiy bilimga asoslangan.** Sabablar "ehtimoli
  yuqori/o'rtacha/past" deb beriladi — bu tekshirish tartibi, tasdiqlangan nosozlik emas. Ishlab chiqaruvchining
  aniq raqamlari (bosim, qarshilik, moment) keltirilmagan.
- **Akkumulyator me'yorlari umumiy** (12.6 V tinch, 9.6 V dan past emas o't oldirishda, 13.5–14.8 V ishlab turganda);
  ELM327 kuchlanishni adapter kontaktida o'lchaydi — o't oldirish paytidagi qisqa pasayishni o'tkazib yuborishi mumkin
  (shuning uchun bu bosqich ishonchi "past"). Aniq xulosa uchun yuklama vilkasi yoki tester kerak.
- **Xizmat oraliqlari va eslatma kunlari standart qiymatlar** — har bir avtomobil uchun o'zgartiriladi;
  ishlab chiqaruvchi talabi sifatida berilmaydi.
- USB ELM327 va haydash paytidagi doimiy ogohlantirishlar qo'shilmagan (adapter doimiy ulanib turishini talab qiladi).

## Real avtomobilda sinov ro'yxati
1. Zajiganie yoqiq → Bluetooth/BLE/Wi-Fi orqali ulanish → protokol va kuchlanish ko'rinadi.
2. "Xatolar" → o'qish; Check Engine holati MIL bilan mos kelishini tekshirish.
3. "Datchiklar" → RPM/harorat real qiymatlar bilan solishtirish.
4. "Probeg" → paneldagi qiymatni kiritib tekshirish; Terminal'da `01A6`, `0908`, `017F` javoblarini ko'rish.
5. "Sarf" → yoqilg'i quyish orasidagi real sarf bilan solishtirish, kerak bo'lsa dvigatel hajmini tuzatish.
6. "Bloklar" → modelni tanlash → skan; Terminal'da `643`/`543` kabi javoblarni kuzatish.
7. Ulangandan keyin kalitni o'chirib "Xatolar" → o'qish: "natija noma'lum" chiqishi kerak ("xato yo'q" emas).
8. Adapterni tekshiruv o'rtasida sug'urib olish: "Aloqa uzildi" chiqishi va tarixga chala yozuv tushmasligi kerak.
9. "Akkumulyator testi" → tinch holat (dvigatel o'chiq, 1 soatdan keyin), o't oldirish, salt yurish, yuklama (fara, ventilyator).
10. "Datchiklar" → datchikni bosib grafik → yozib olish → Excel ulashish (Telegram).
