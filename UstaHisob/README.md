# UstaHisob

> Bu papka SaveVid repozitoriyi ichida joylashgan alohida loyiha. Android Studio'da aynan `UstaHisob/` papkasini oching.

**UstaHisob** — qurilish va ta'mirlash ishlari uchun Android ilova. U materiallar miqdorini, ularning narxini va umumiy xarajatni hisoblaydi. Ilova **internetsiz** ishlaydi, narxlar **O'zbekiston so'mida (UZS)** ko'rsatiladi, ularni foydalanuvchi o'zi kiritadi.

- **Versiya:** 0.5.0 (texnik topshiriqning 1–5-bosqichlari)
- **Platforma:** Android 8.0 va undan yangi
- **Til:** o'zbek tili

## Ilova nima qiladi

| Bo'lim | Imkoniyatlar |
|---|---|
| Qurilish hisoblagichlari | G'isht, blok (gazoblok/penoblok), beton (plita, lentali poydevor, ustun; M100–M400), sement qorishmasi, qum va shag'al |
| Pardoz ishlari | Kafel va metlax (plitka, quti, yelim, fuga), laminat va parket (qadoq, podlojka, plintus), bo'yoq va grunt, suvoq (mayak profillari bilan), shpaklyovka |
| Ta'mirlash hisoblagichi | Xona o'lchamlari, eshik va derazalar ro'yxati → pol, shift va devorlar maydoni, xona hajmi; devor, pol va shift uchun pardoz turi tanlanadi → xonaga kerakli materiallar ro'yxati va xarajati |
| Kalkulyator va birliklar | Oddiy kalkulyator (foiz, qavslar), uzunlik, maydon (sotix, gektar), hajm va og'irlik birliklarini o'tkazish, foiz hisoblagichi |
| Hisob-kitoblar tarixi | Natijani saqlash, ko'rish, nusxa olish va o'chirish |

Har bir natijada alohida ko'rsatiladi: **aniq miqdor**, **zaxira foizi**, **tavsiya etilgan xarid miqdori** va **narx**. Dona va qoplar butun songa yaxlitlanadi.

> ⚠️ Natijalar taxminiy. Yuk ko'taruvchi konstruksiyalar (poydevor, ustun, plita), elektr va gaz tizimlari bo'yicha hisob-kitoblarni mutaxassis tasdiqlashi shart.

Keyingi bosqichlarda qo'shiladi: usta ish haqi, materiallar katalogi, to'liq smeta, elektr va santexnika, tarixni tahrirlash, PDF/Excel eksport.

## APK fayllar

| Fayl | Qaysi telefon uchun |
|---|---|
| [`APK/UstaHisob-v0.5.0.apk`](APK/UstaHisob-v0.5.0.apk) | **Android 8.0 va undan yangi barcha telefonlar** (Samsung, Xiaomi/Redmi, Honor, Huawei, Realme va boshqalar). Bitta universal fayl: ilova sof Kotlin'da yozilgan, protsessorga bog'liq qismlari yo'q, shuning uchun arm64, armeabi va x86 qurilmalarda bir xil ishlaydi. |

Bu fayl test (debug) imzosi bilan imzolangan, shuning uchun telefonga to'g'ridan-to'g'ri o'rnatiladi. Google Play uchun keyinchalik alohida release imzo kaliti kerak bo'ladi.

## Telefonga o'rnatish

1. Telefonda ushbu sahifani oching va `APK/UstaHisob-v0.5.0.apk` faylini yuklab oling. To'g'ridan-to'g'ri havola:
   `https://github.com/Islombek2526/SaveVid/raw/main/UstaHisob/APK/UstaHisob-v0.5.0.apk`
2. Yuklangan faylni oching ("Yuklanmalar" / "Fayllar" ilovasida).
3. Telefon **"Noma'lum manbalardan o'rnatish"** ruxsatini so'rasa, brauzer yoki fayl menejeri uchun shu ruxsatni yoqing:
   *Sozlamalar → Ilovalar → (Chrome yoki Fayllar) → Noma'lum ilovalarni o'rnatish → Ruxsat berish*.
4. **"O'rnatish"** tugmasini bosing.
5. Google Play Protect ogohlantirish chiqarsa: **"Baribir o'rnatish"** ni tanlang. Ilova Play Market'dan emasligi uchun shunday chiqadi. Ilova internet ruxsatini so'ramaydi.

Yangi versiyani o'rnatganda eski versiyani o'chirish shart emas: saqlangan hisoblar o'chmaydi.

## Dasturchilar uchun

- Kotlin, Jetpack Compose, MVVM, Room (SQLite), minSdk 26, targetSdk 35
- `app/src/main/java/uz/ustahisob/calc/` — hamma formulalar (sof Kotlin, unit-testlar bilan)
- `data/` — Room bazasi, `ui/` — ekranlar va ViewModel'lar

```
./gradlew testDebugUnitTest   # formulalar testlari
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
```

Android Studio'da ochganda `local.properties` fayli avtomatik yaratiladi.

### Asosiy formulalar

- **G'isht:** terim hajmi = (L·H − teshiklar)·qalinlik; 1 m³ dagi g'isht = 1/((l+c)(b+c)(h+c)) (oddiy g'isht, 10 mm chok bilan ≈ 394 dona/m³).
- **Blok:** soni = sof maydon / ((l+c)(h+c)); yelim ≈ 25 kg/m³.
- **Beton:** shakl bo'yicha hajm; 1 m³ uchun taxminiy tarkib (M400 sement bilan).
- **Qorishma:** quruq aralashma = hajm × 1,3; sement va qum hajm bo'yicha nisbatda.
- **Kafel:** soni = maydon / ((a+c)(b+c)); fuga (kg/m²) = (A+B)/(A·B)·C·H·1,6.
- **Laminat:** qadoq = maydon / qadoqdagi m²; plintus = perimetr − eshiklar eni.
- **Bo'yoq:** litr = maydon × sarf × qatlamlar soni.
- **Suvoq / shpaklyovka:** kg = maydon × qalinlik × solishtirma sarf.
- **Oboy:** polosalar = ⌈uzunlik / rulon eni⌉; rulonlar = ⌈polosalar / ⌊rulon uzunligi / (H + rapport + 0,1)⌋⌉.
- **Xona:** devorlar = 2(L+B)·H − eshik va derazalar; bir xil materiallar (masalan, devor va shift bo'yog'i) bitta qatorga birlashtiriladi.
