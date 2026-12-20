#!/bin/sh
# Linux / macOS uchun ishga tushirgich
cd "$(dirname "$0")" || exit 1
echo " 1 - Tekshirish (hech narsa o'chirilmaydi)"
echo " 2 - Tozalash"
printf "Tanlang (1 yoki 2): "
read t
MODE=tekshir; [ "$t" = "2" ] && MODE=tozala
if ! adb get-state >/dev/null 2>&1; then
  echo "Telefon topilmadi! USB debugging yoqilganini va ruxsat berilganini tekshiring."
  exit 1
fi
adb push telefon_tozala.sh /data/local/tmp/telefon_tozala.sh >/dev/null
adb shell sh /data/local/tmp/telefon_tozala.sh "$MODE"
adb shell rm -f /data/local/tmp/telefon_tozala.sh
