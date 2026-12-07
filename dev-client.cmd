@echo off
setlocal
cd /d "%~dp0"
call "%~dp0gradlew.bat" prepareDevClient
if errorlevel 1 exit /b %errorlevel%
if defined JAVA_HOME (
    "%JAVA_HOME%\bin\java.exe" "@build\dev-hot\java.args"
) else (
    java.exe "@build\dev-hot\java.args"
)
exit /b %errorlevel%
