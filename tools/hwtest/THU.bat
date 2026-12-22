@echo off
chcp 65001 >nul
title Thu giai ma phim 4K bang card
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0thu.ps1"
notepad "%~dp0ket-qua.txt"
