@echo off
cd /d "%~dp0"
python collector.py
if errorlevel 1 pause
