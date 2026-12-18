@echo off
rem JM Lite UI tuner launcher - starts local static server on port 8766 and opens browser
cd /d "%~dp0"
where node >nul 2>nul
if errorlevel 1 (
  echo [ERROR] node not found on PATH. Install Node.js first.
  pause
  exit /b 1
)
rem open browser after a short delay so the server is ready
powershell -NoProfile -Command "Start-Sleep -Seconds 2; Start-Process 'http://127.0.0.1:8766/'"
echo JM Lite UI Tuner -> http://127.0.0.1:8766/
echo Keep this window open. Press Ctrl+C to stop the server.
node server.mjs
pause
