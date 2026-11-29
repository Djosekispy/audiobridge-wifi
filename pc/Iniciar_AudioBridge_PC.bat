@echo off
title AudioBridge PC (Windows Nativo)
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0AudioBridgeWin.ps1" %*
if errorlevel 1 (
    echo.
    echo Ocorreu um erro ao executar o AudioBridge PC.
    pause
)
