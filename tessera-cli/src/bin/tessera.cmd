@echo off
setlocal
set "java=java"
if defined JAVA_HOME set "java=%JAVA_HOME%\bin\java.exe"
"%java%" -cp "%~dp0..\lib\*;%~dp0..\examples\common\*;%~dp0..\examples\static\*" dev.nthings.tessera.cli.Tessera %*
