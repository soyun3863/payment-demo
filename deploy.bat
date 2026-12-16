@echo off
chcp 65001 >nul
rem ====================================================================
rem deploy.bat : ROOT.war 를 로컬 Tomcat 에 배포하고 Tomcat 을 재시작한다.
rem   수동 배포(shutdown -> WAR 교체 -> startup)를 스크립트로 만든 것.
rem   사용법: deploy.bat [WAR 경로]   (생략 시 build\libs\ROOT.war)
rem ====================================================================

rem ★★★ 여기만 본인 환경에 맞게 수정하세요 ★★★
set "TOMCAT_HOME=C:\apache-tomcat-9.0.125"
rem Tomcat 을 실행할 JDK (Jenkins 는 JDK21 이지만 Tomcat 9 + 이 앱은 JDK 8 로 실행). 비워두면 시스템 JAVA_HOME 사용
set "TOMCAT_JAVA_HOME=C:\Program Files\Java\jdk1.8.0_361"
rem ★★★★★★★★★★★★★★★★★★★★★★★★★★★★★★★

setlocal
set "WAR_FILE=%~1"
if "%WAR_FILE%"=="" set "WAR_FILE=build\libs\ROOT.war"

if not exist "%WAR_FILE%" (
    echo [ERROR] WAR 파일이 없습니다: %WAR_FILE%
    exit /b 1
)
if not exist "%TOMCAT_HOME%\bin\catalina.bat" (
    echo [ERROR] TOMCAT_HOME 경로를 확인하세요: %TOMCAT_HOME%
    exit /b 1
)

if not "%TOMCAT_JAVA_HOME%"=="" set "JAVA_HOME=%TOMCAT_JAVA_HOME%"
set "CATALINA_HOME=%TOMCAT_HOME%"

echo [1/4] Tomcat 종료
call "%TOMCAT_HOME%\bin\shutdown.bat"
rem 종료될 시간을 준다 (Jenkins 비대화형 환경에서는 timeout 명령이 실패하므로 ping 으로 대기)
ping -n 6 127.0.0.1 >nul

echo [2/4] 기존 ROOT 삭제
if exist "%TOMCAT_HOME%\webapps\ROOT" rmdir /s /q "%TOMCAT_HOME%\webapps\ROOT"
if exist "%TOMCAT_HOME%\webapps\ROOT.war" del /f /q "%TOMCAT_HOME%\webapps\ROOT.war"

echo [3/4] WAR 복사
copy /y "%WAR_FILE%" "%TOMCAT_HOME%\webapps\ROOT.war" >nul
if errorlevel 1 (
    echo [ERROR] WAR 복사 실패
    exit /b 1
)

echo [4/4] Tomcat 시작
rem Jenkins 는 빌드가 끝나면 그 빌드에서 띄운 프로세스를 종료시킨다.
rem 아래 값을 주면 Tomcat 이 빌드 종료 후에도 살아있다.
set "BUILD_ID=dontKillMe"
set "JENKINS_NODE_COOKIE=dontKillMe"
call "%TOMCAT_HOME%\bin\startup.bat"

echo 배포 완료. 기동까지 10~20초 걸립니다: http://localhost:8080/
endlocal
exit /b 0
