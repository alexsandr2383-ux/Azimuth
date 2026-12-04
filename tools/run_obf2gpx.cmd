@echo off
rem POI из карты OsmAnd (.obf) в GPX для Азимута.
rem Перетащите .obf на этот файл или запустите двойным кликом и введите путь.
setlocal
cd /d "%~dp0.."
if "%~1"=="" (
  set /p OBF="Путь к файлу .obf: "
) else (
  set OBF=%~1
)
set /p OUT="Куда сохранить GPX (Enter = poi.gpx): "
if "%OUT%"=="" set OUT=poi.gpx
python tools\obf2gpx.py "%OBF%" -o "%OUT%"
echo.
pause
