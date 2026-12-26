@echo off
rem Double-click to choose an article, or drop a Markdown file on this one.
powershell -NoProfile -STA -ExecutionPolicy Bypass -File "%~dp0scripts\publish-article.ps1" -File "%~1"
echo.
pause
