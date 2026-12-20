@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo ==============================================
echo   TELEFON TOZALAGICH (Windows)
echo ==============================================
echo  1 - Tekshirish (hech narsa o'chirilmaydi)
echo  2 - Tozalash
echo.
set /p TANLOV=Tanlang (1 yoki 2): 
set MODE=tekshir
if "%TANLOV%"=="2" set MODE=tozala

adb start-server >nul 2>&1
adb get-state >nul 2>&1
if errorlevel 1 (
  echo.
  echo Telefon topilmadi! USB kabelni ulang, "USB orqali nosozliklarni tuzatish"ni yoqing
  echo va telefonda chiqqan oynada "Ruxsat berish"ni bosing.
  pause
  exit /b 1
)

adb push telefon_tozala.sh /data/local/tmp/telefon_tozala.sh >nul
adb shell "sed -i 's/\r$//' /data/local/tmp/telefon_tozala.sh"
adb shell sh /data/local/tmp/telefon_tozala.sh %MODE%
adb shell rm -f /data/local/tmp/telefon_tozala.sh
echo.
pause
