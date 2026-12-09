@echo off
pwsh.exe -NoProfile -File "%~dp0Start-MzFitSync.ps1" %*
if errorlevel 1 pause
