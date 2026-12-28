@echo off
setlocal
cd /d "%~dp0"
if exist "%USERPROFILE%\.jdks\ms-17.0.17\bin\java.exe" set "JAVA_HOME=%USERPROFILE%\.jdks\ms-17.0.17"
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
echo [DR] Launching Dev2 in runs\client2
call gradlew.bat runClient2 --offline --console=plain
set "RC=%ERRORLEVEL%"
if not "%RC%"=="0" (
    echo [DR] runClient2 failed. See runs\client2\logs\latest.log
    pause
)
exit /b %RC%
