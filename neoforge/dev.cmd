@echo off
setlocal
cd /d "%~dp0"
if exist "..\.tools\java21\bin\javac.exe" set "JAVA_HOME=%~dp0..\.tools\java21"
call gradlew.bat %*
exit /b %errorlevel%
