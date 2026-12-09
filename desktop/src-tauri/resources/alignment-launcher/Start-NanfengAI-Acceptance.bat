@echo off
setlocal
set "PSModulePath="
chcp 65001 >nul
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0Start.ps1" %*
if errorlevel 1 pause

endlocal
