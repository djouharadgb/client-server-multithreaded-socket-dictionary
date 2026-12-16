@echo off
rem =====================================================================
rem  Lance toute la batterie de tests (Windows).
rem  Usage : ouvrir un terminal (cmd ou PowerShell) puis
rem            tests\run_windows.bat [--full]
rem    --full : ajoute le test d'inactivite de 60 s (R8)
rem  Les journaux sont enregistres dans tests\results\
rem =====================================================================
setlocal EnableDelayedExpansion
cd /d "%~dp0.."
if errorlevel 1 (
    echo [ERREUR] dossier du projet introuvable
    exit /b 1
)
chcp 65001 >nul

where javac >nul 2>nul
if errorlevel 1 (
    echo [ERREUR] javac introuvable : installez un JDK 11 ou plus et ajoutez-le au PATH.
    exit /b 1
)

echo === Compilation ===
if exist tests\out rmdir /s /q tests\out
mkdir tests\out
set "FILES="
for /r src %%f in (*.java) do set FILES=!FILES! "%%f"
for %%f in (tests\*.java) do set FILES=!FILES! "%%f"
javac -encoding UTF-8 -d tests\out !FILES!
if errorlevel 1 (
    echo [ERREUR] La compilation a echoue.
    exit /b 1
)

set "RC=0"
set "JAVA=java -Dfile.encoding=UTF-8 -cp tests\out"

echo.
echo ################################################################
echo # 1/5  Cas limites et erreurs - fichier, reseau, protocole
echo ################################################################
%JAVA% EdgeCaseTests %*
if errorlevel 1 set "RC=1"

echo.
echo ################################################################
echo # 2/5  Charge : 20 clients x 50 requetes
echo ################################################################
%JAVA% LoadTest --clients 20 --requests 50 --pool 10
if errorlevel 1 set "RC=1"

echo.
echo ################################################################
echo # 3/5  Montee en charge : 100 clients x 20 requetes
echo ################################################################
%JAVA% LoadTest --clients 100 --requests 20 --pool 10
if errorlevel 1 set "RC=1"

echo.
echo ################################################################
echo # 4/5  Capacite : 20 clients connectes en meme temps, pool = 20
echo ################################################################
%JAVA% LoadTest --clients 20 --requests 10 --hold 7 --pool 20
if errorlevel 1 set "RC=1"

echo.
echo ################################################################
echo # 5/5  Limite du pool : 20 clients en meme temps, pool = 10 - 10 servis attendus
echo ################################################################
%JAVA% LoadTest --clients 20 --requests 10 --hold 7 --pool 10 --expect 10
if errorlevel 1 set "RC=1"

echo.
echo Journaux enregistres dans : tests\results\
if "%RC%"=="0" (
    echo TOUS LES TESTS SONT PASSES
) else (
    echo AU MOINS UN TEST A ECHOUE - voir les lignes [FAIL] / RESULTAT : FAIL ci-dessus
)
exit /b %RC%
