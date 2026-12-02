@echo off
rem Double-click to install Ridge on your TV. Runs ridge-setup.ps1 from this folder.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0ridge-setup.ps1" %*
