# Telefon tozalagich (Android)

Kompyuter orqali (ADB) telefonni tozalaydi. Root kerak emas.

## Nimani tozalaydi
1. **Barcha ilovalarning ichki keshi** — `pm trim-caches` (Sozlamalardagi "Keshni tozalash"ni hamma ilova uchun bir martada qiladi)
2. **Tashqi keshlar** — `Android/data/<ilova>/cache`
3. **O'chirilgan ilovalarning qoldiqlari** — `Android/data`, `Android/obb`, `Android/media` ichida o'rnatilmagan ilovalarning papkalari
4. **Keraksiz fayllar** — `.thumbnails` (eskizlar), `LOST.DIR`, `.Trash`, `.tmp`, `.log`, chala yuklanmalar
5. **Download'dagi APK fayllar** — faqat ro'yxat ko'rsatiladi, o'chirilmaydi

Rasmlar, videolar, hujjatlar, WhatsApp/Telegram fayllari va o'rnatilgan ilovalarning ma'lumotlariga tegilmaydi.

## Tayyorlash (bir marta)
1. Telefonda: **Sozlamalar → Telefon haqida → "Build raqami"** ustiga 7 marta bosing (Dasturchi rejimi yoqiladi).
2. **Sozlamalar → Dasturchilar uchun → "USB orqali nosozliklarni tuzatish" (USB debugging)** ni yoqing.
3. Kompyuterga Google'ning **Platform-tools** paketini yuklang:
   https://developer.android.com/tools/releases/platform-tools
   Arxivni oching va shu papkadagi fayllarni (`adb.exe` va boshqalar) ham shu papkaga ko'chiring.
4. Telefonni USB kabel bilan ulang, telefonda chiqqan oynada **"Ruxsat berish"** ni bosing.

## Ishlatish
- **Windows:** `tozalash.bat` ustiga ikki marta bosing.
- **Linux / macOS:** `./tozalash.sh`

Avval **1 — Tekshirish** ni tanlang: nima o'chirilishini va qancha joy bo'shashini ko'rasiz.
Hammasi to'g'ri bo'lsa, **2 — Tozalash** ni tanlang.

## Eslatmalar
- O'chirilgan o'yinning OBB fayllari ham o'chadi — o'yinni qayta o'rnatsangiz, qayta yuklab oladi.
- Android 14+ ba'zi telefonlarda `Android/data` ga kirishni bloklaydi; u holda 2- va 3-qadamlar qisman ishlaydi, qolganlari ishlayveradi.
