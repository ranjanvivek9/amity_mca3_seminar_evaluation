@echo off
setlocal
powershell -NoProfile -ExecutionPolicy RemoteSigned -File "%~dp0build.ps1" -Run
if errorlevel 1 pause
endlocal

