@echo off
setlocal
title OUTBROKER3 Local Launcher (No Docker)

echo Launching OUTBROKER (Backend + Admin Web) using PostgreSQL 19 + PostGIS database 'outbroker_db3'...
echo.

if "%~1"=="" (
    powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\start-local.ps1" -DbProfile default
) else (
    powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\start-local.ps1" %*
)
set "EXIT_CODE=%ERRORLEVEL%"

if not "%EXIT_CODE%"=="0" (
    echo.
    echo ============================================================
    echo   OUTBROKER3 launcher exited with error code %EXIT_CODE%.
    echo   Review the messages above before closing this window.
    echo ============================================================
    pause
)

exit /b %EXIT_CODE%
