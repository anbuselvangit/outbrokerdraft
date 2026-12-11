@echo off
setlocal
title OUTBROKER3 Local Launcher (No Docker)

echo Launching OUTBROKER3 (Backend + Admin Web) using local PostgreSQL database 'outbroker3'...
echo.

powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\start-local.ps1" -DbProfile postgres-local %*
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
