@echo off
chcp 65001 >nul
cd /d "%~dp0"
where java >nul 2>nul
if errorlevel 1 (
 echo HIBA: Java 17 vagy ujabb szukseges.
 pause
 exit /b 1
)
echo RETRO CONTROL v2.4.1 - Keszitette: Farkas Tamas
java -jar "RetroArcade-v2.4.1.jar"
if errorlevel 1 (
 echo A JAVA program nem indult el. Ellenorizd a hibauzenetet.
 pause
)
