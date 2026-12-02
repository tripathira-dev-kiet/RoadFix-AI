@echo off
title RoadFix AI - Smart Municipal Platform (MongoDB Edition)
color 0b
echo =====================================================================
echo       RoadFix AI - Smart Municipal Platform (MongoDB Edition)
echo =====================================================================
echo.

echo [1/3] Ensuring Port 8082 is clear...
for /f "tokens=5" %%p in ('netstat -aon ^| findstr :8082') do (
    taskkill /F /PID %%p >nul 2>&1
)
taskkill /F /IM java.exe >nul 2>&1
timeout /t 1 /nobreak >nul 2>&1

echo [2/3] Checking Java Environment...
if exist "C:\Program Files\Java\jdk-24\bin\java.exe" (
    set "JAVA_HOME=C:\Program Files\Java\jdk-24"
    set "PATH=C:\Program Files\Java\jdk-24\bin;%PATH%"
) else if exist "C:\Program Files\Java\jdk-21\bin\java.exe" (
    set "JAVA_HOME=C:\Program Files\Java\jdk-21"
    set "PATH=C:\Program Files\Java\jdk-21\bin;%PATH%"
)

where java >nul 2>&1
if %ERRORLEVEL% NEQ 0 (
    echo [ERROR] Java not found on your system! Please install JDK 21 or 24.
    pause
    exit /b 1
)

echo [3/3] Starting RoadFix AI Server on http://localhost:8082 ...
echo [INFO] Loading configuration from .env (MongoDB: roadfix_db)...
echo.

cd /d "%~dp0Backend"

REM Open web browser after 3 seconds
start "" cmd /c "timeout /t 3 /nobreak >nul 2>&1 & start http://localhost:8082/"

REM Start the application directly with compiled JAR for instant startup
if exist "target\roadfix-backend-1.0.0.jar" (
    java -jar target\roadfix-backend-1.0.0.jar
) else (
    call .\mvnw.cmd spring-boot:run
)

if %ERRORLEVEL% NEQ 0 (
    echo.
    echo [ERROR] Spring Boot could not start or was closed.
    echo Press any key to exit...
    pause >nul
)
