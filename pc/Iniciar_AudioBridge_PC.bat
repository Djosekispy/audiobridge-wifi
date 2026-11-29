@echo off
title AudioBridge PC (Windows Nativo)
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0AudioBridgeWin.ps1" %*
echo.
pause
