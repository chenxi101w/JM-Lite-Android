@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

set "PY=D:\App\Code\Python\3.11\python.exe"
if not exist "%PY%" set "PY=python"

echo [UI-Tuner] 目录：%CD%
echo [UI-Tuner] 启动本地服务 http://127.0.0.1:8766/
echo [UI-Tuner] 关闭此窗口即停止服务。
echo.

start "" "http://127.0.0.1:8766/"
"%PY%" -m http.server 8766
