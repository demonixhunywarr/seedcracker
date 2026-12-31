@echo off
cd /d "%~dp0"
call gradlew.bat build
if errorlevel 1 (
  echo.
  echo Build FAILED. Copy the red error text above and send it to get it fixed.
) else (
  echo.
  echo Done. Your mod is build\libs\azarloo-seed-cracker-1.0.0.jar
)
pause
