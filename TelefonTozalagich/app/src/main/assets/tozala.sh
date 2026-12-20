#!/system/bin/sh
# ILOVA ICHIDAGI VERSIYA
# Telefon tozalagich — telefonning o'zida (adb shell orqali) ishlaydi.
# Ishlatish:  sh telefon_tozala.sh tekshir   -> faqat ko'rsatadi, hech narsa o'chirmaydi
#             sh telefon_tozala.sh tozala    -> haqiqatan o'chiradi

MODE="${1:-tekshir}"
SD="${SDCARD_ROOT:-/sdcard}"
TOTAL=0
# shell (2000) yoki root (0) bo'lsa — to'liq rejim, aks holda cheklangan
UID_NOW=$(id -u 2>/dev/null)
FULL=0
case "$UID_NOW" in 0|2000) FULL=1 ;; esac

case "$MODE" in
  tekshir|tozala) ;;
  *) echo "Noto'g'ri rejim: $MODE  (tekshir yoki tozala)"; exit 1 ;;
esac

size_kb() {
  s=$(du -sk "$1" 2>/dev/null | tail -n 1)
  s="${s%%[!0-9]*}"
  echo "${s:-0}"
}

human() {
  kb=$1
  if [ "$kb" -ge 1048576 ]; then
    echo "$((kb / 1048576)).$(( (kb % 1048576) * 10 / 1048576 )) GB"
  elif [ "$kb" -ge 1024 ]; then
    echo "$((kb / 1024)) MB"
  else
    echo "$kb KB"
  fi
}

# Yo'lni o'chiradi (yoki tekshir rejimida faqat ko'rsatadi)
remove() {
  p="$1"
  [ -e "$p" ] || return 0
  kb=$(size_kb "$p")
  [ "$kb" -le 0 ] 2>/dev/null && [ -z "$(ls -A "$p" 2>/dev/null)" ] && [ -d "$p" ] && return 0
  TOTAL=$((TOTAL + kb))
  printf "  %-10s %s\n" "$(human "$kb")" "$p"
  if [ "$MODE" = "tozala" ]; then
    rm -rf "$p" 2>/dev/null || echo "    ! o'chirib bo'lmadi (ruxsat yo'q)"
  fi
}

echo "=============================================="
echo "  TELEFON TOZALAGICH   rejim: $MODE"
if [ $FULL -eq 1 ]; then echo "  To'liq rejim (Shizuku)"; else echo "  Cheklangan rejim (Shizukusiz)"; fi
echo "=============================================="
[ "$MODE" = "tekshir" ] && echo "  (Hech narsa o'chirilmaydi, faqat ro'yxat)"
echo

echo "Bo'sh joy (oldin):"
df -h /data 2>/dev/null | tail -n 1
echo

# ---------- 1. Barcha ilovalarning ichki keshi ----------
echo "[1] Barcha ilovalarning ichki keshi (/data/data/*/cache)"
if [ $FULL -eq 0 ]; then
  echo "  - Shizuku kerak (cheklangan rejimda o'tkazib yuborildi)"
elif [ "$MODE" = "tozala" ]; then
  if pm trim-caches 999G >/dev/null 2>&1; then
    echo "  OK: tizim barcha ilovalar keshini tozaladi"
  else
    echo "  ! pm trim-caches ishlamadi"
  fi
else
  echo "  Tozalash rejimida 'pm trim-caches' bilan hammasi tozalanadi"
fi
echo

# O'rnatilgan ilovalar ro'yxati
PKGS=""
[ $FULL -eq 1 ] && PKGS=$(pm list packages 2>/dev/null | sed 's/^package://' | tr -d '\r')
PKG_COUNT=$(echo "$PKGS" | grep -c '\.')

# ---------- 2. Tashqi keshlar (Android/data/*/cache) ----------
echo "[2] Ilovalarning tashqi keshi (Android/data/*/cache)"
if [ $FULL -eq 0 ]; then
  echo "  - Shizuku kerak (cheklangan rejimda o'tkazib yuborildi)"
elif [ -d "$SD/Android/data" ] && ls "$SD/Android/data" >/dev/null 2>&1; then
  for d in "$SD"/Android/data/*/; do
    d="${d%/}"
    [ -d "$d/cache" ] && remove "$d/cache"
  done
else
  echo "  ! Android/data papkasiga kirish yo'q (Android 14+ da bloklangan bo'lishi mumkin)"
fi
echo

# ---------- 3. O'chirilgan ilovalardan qolgan papkalar ----------
echo "[3] O'chirib tashlangan ilovalarning qoldiq papkalari"
if [ $FULL -eq 0 ]; then
  echo "  - Shizuku kerak (cheklangan rejimda o'tkazib yuborildi)"
elif [ "$PKG_COUNT" -lt 10 ]; then
  echo "  ! Ilovalar ro'yxatini olib bo'lmadi — xavfsizlik uchun bu qadam o'tkazib yuborildi"
else
  for base in data obb media; do
    dir="$SD/Android/$base"
    [ -d "$dir" ] || continue
    for d in "$dir"/*/; do
      d="${d%/}"
      name="${d##*/}"
      [ "$name" = "*" ] && continue
      case "$name" in *.*) ;; *) continue ;; esac   # paket nomiga o'xshamasa — tegmaymiz
      case "$name" in .*) continue ;; esac
      echo "$PKGS" | grep -qxF "$name" || remove "$d"
    done
  done
fi
echo

# ---------- 4. Boshqa keraksiz fayllar ----------
echo "[4] Eskizlar (thumbnails), LOST.DIR, vaqtinchalik fayllar"
remove "$SD/DCIM/.thumbnails"
remove "$SD/Pictures/.thumbnails"
remove "$SD/Movies/.thumbnails"
remove "$SD/Music/.thumbnails"
remove "$SD/LOST.DIR"
remove "$SD/.Trash"
for f in "$SD"/*.tmp "$SD"/*.log "$SD"/Download/*.tmp "$SD"/Download/*.crdownload "$SD"/Download/*.part; do
  [ -f "$f" ] && remove "$f"
done
echo

# ---------- 5. Faqat ma'lumot: yuklab olingan APK fayllar ----------
echo "[5] Download papkasidagi APK fayllar (o'chirilmaydi, faqat ma'lumot)"
found=0
for f in "$SD"/Download/*.apk; do
  [ -f "$f" ] || continue
  found=1
  printf "  %-10s %s\n" "$(human "$(size_kb "$f")")" "$f"
done
[ $found -eq 0 ] && echo "  yo'q"
echo

echo "=============================================="
if [ "$MODE" = "tozala" ]; then
  EXTRA=""; [ $FULL -eq 1 ] && EXTRA=" + ichki keshlar"
  echo "  Tozalandi (taxminan): $(human $TOTAL)$EXTRA"
  echo
  echo "Bo'sh joy (keyin):"
  df -h /data 2>/dev/null | tail -n 1
else
  EXTRA=""; [ $FULL -eq 1 ] && EXTRA=" + ichki keshlar"
  echo "  Tozalash mumkin: $(human $TOTAL)$EXTRA"
  echo "  Tozalash uchun TOZALASH tugmasini bosing."
fi
echo "=============================================="
