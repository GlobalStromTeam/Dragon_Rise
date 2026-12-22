@echo off
chcp 65001 >nul
setlocal
set SRC=E:\vehicle-addition\build\libs\sbw_addition-1.1.33-all.jar
set DST_LIBS=E:\Dragon_Rise\libs\sbw_addition-1.1.33-all.jar
set DST_REPO=E:\Dragon_Rise\local_repo\sbw_addition\sbw_addition\1.1.33-all\sbw_addition-1.1.33-all.jar
set REMAP_CACHE=%USERPROFILE%\.gradle\caches\forge_gradle\deobf_dependencies\sbw_addition

if not exist "%SRC%" (
    echo [错误] 找不到源 jar: %SRC%
    echo 请先构建 vehicle-addition 项目。
    pause
    exit /b 1
)

echo 源 jar: %SRC%
for %%A in ("%SRC%") do echo   大小 %%~zA 字节   时间 %%~tA
echo.

echo [1/3] 覆盖 libs 与 local_repo ...
copy /Y "%SRC%" "%DST_LIBS%" >nul
copy /Y "%SRC%" "%DST_REPO%" >nul

echo [2/3] 清除 remap 缓存 ...
if exist "%REMAP_CACHE%" (rmdir /S /Q "%REMAP_CACHE%") else (echo   无缓存)

echo [3/3] 重新编译（触发 ForgeGradle remap）...
cd /d E:\Dragon_Rise
call gradlew.bat compileJava --offline

echo.
echo 完成。可以直接运行 runclient.bat 进游戏验证。
pause
