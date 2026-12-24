@echo off
rem Starts beatoraja with BMS Training Tool. Only needed when beatoraja is not started with beatoraja.exe.
cd /d "%~dp0"
if not exist beatoraja.jar (
  echo beatoraja.jar was not found. Put this file in the same folder as beatoraja.jar.
  pause
  exit /b 1
)
set "JAVAW=javaw.exe"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javaw.exe" set "JAVAW=%JAVA_HOME%\bin\javaw.exe"
if exist jre\bin\javaw.exe set "JAVAW=jre\bin\javaw.exe"
start "" "%JAVAW%" -Xms1g -Xmx4g -javaagent:bms-training-tool/bms-training-tool.jar -jar beatoraja.jar %*
