@echo off
setlocal enabledelayedexpansion
chcp 65001 >nul

set DOCKER_IMAGE=tailscale-android-build-amd64-041425-1

if "%1"=="" (
    set TARGET=shell
) else (
    set TARGET=%1
)

echo.
echo ===== Tailscale Android Build =====
echo Project: %cd%
echo.

REM Check Docker
docker ps -q >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Docker not running. Please start Docker Desktop.
    exit /b 1
)

echo [OK] Docker connected
echo.

REM Check image
docker images -q %DOCKER_IMAGE% >nul 2>&1
if errorlevel 1 (
    echo [INFO] Docker image not found. Building...
    echo [INFO] This may take 10-15 minutes. Please wait...
    echo.
    
    docker build -f docker/DockerFile.amd64-build -t %DOCKER_IMAGE% .
    
    if errorlevel 1 (
        echo [ERROR] Image build failed
        exit /b 1
    )
    echo [OK] Image build completed
    echo.
)

REM Execute command
set VOLUME_MOUNT=%cd%:/build/tailscale-android

if "%TARGET%"=="shell" (
    echo [INFO] Starting interactive shell...
    echo [INFO] Container directory: /build/tailscale-android
    echo [INFO] Local directory: %cd%
    echo.
    docker run --rm -v %VOLUME_MOUNT% -it %DOCKER_IMAGE% /bin/bash
) else if "%TARGET%"=="debug" (
    echo [INFO] Building debug APK...
    docker run --rm -v %VOLUME_MOUNT% -it %DOCKER_IMAGE% bash -c ^
        "cd /build/tailscale-android && make tailscale-debug.apk"
) else if "%TARGET%"=="release" (
    echo [INFO] Building release AAB...
    docker run --rm -v %VOLUME_MOUNT% -it %DOCKER_IMAGE% bash -c ^
        "cd /build/tailscale-android && make release"
) else (
    echo Usage: build.bat [shell^|debug^|release]
    exit /b 1
)

if errorlevel 1 (
    echo [ERROR] Build failed
    exit /b 1
)

echo.
echo [OK] Build completed!
if exist tailscale-debug.apk (
    echo [OK] Debug APK: tailscale-debug.apk
)
if exist tailscale-release.aab (
    echo [OK] Release AAB: tailscale-release.aab
)
