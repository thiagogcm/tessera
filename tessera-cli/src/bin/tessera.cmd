@echo off
setlocal
set "java=java"
if defined JAVA_HOME set "java=%JAVA_HOME%\bin\java.exe"
"%java%" -cp "%~dp0..\lib\*" dev.nthings.tessera.cli.Tessera %*
