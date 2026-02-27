@rem ##########################################################################
@rem  Gradle startup script for Windows
@rem  Uses the cached Gradle 8.2 installation from the Gradle user home.
@rem ##########################################################################
@if "%DEBUG%"=="" @echo off

set GRADLE_BIN=C:\Users\salga\.gradle\wrapper\dists\gradle-8.2-bin\bbg7u40eoinfdyxsxr3z4i7ta\gradle-8.2\bin\gradle.bat
set JAVA_HOME=D:\Java

if not exist "%GRADLE_BIN%" (
    echo ERROR: Gradle 8.2 not found at %GRADLE_BIN%
    echo Please open this project in Android Studio to build it.
    exit /b 1
)

call "%GRADLE_BIN%" %*
