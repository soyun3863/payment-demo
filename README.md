# Jenkins CI/CD 연습 프로젝트 (payment-demo)

회사의 수동 배포(`ROOT.war` 빌드 → 서버 업로드 → Tomcat shutdown/startup)를 **Jenkins로 자동화**하는 연습용 프로젝트입니다. Docker는 사용하지 않습니다.

## 파일 구성

| 파일 | 역할 |
|---|---|
| `build.gradle` | 빌드 설정. Spring Boot 2.7.18, WAR 패키징, 산출물 이름 `ROOT.war` |
| `src/main/.../PaymentService.java` | 금액 검증(0 이하/한도 1천만 원 초과 시 예외) + 수수료 3.3% 계산 |
| `src/main/.../PaymentController.java` | `POST /api/payments/validate` |
| `src/test/...` | JUnit 5 테스트 (정상/0원/음수/한도초과/수수료/API) |
| `Jenkinsfile` | 파이프라인: Checkout → Build → Test → Archive → Deploy |
| `deploy.bat` | WAR를 Tomcat `webapps`에 복사하고 Tomcat 재시작. **맨 위 `TOMCAT_HOME` 수정 필요** |

> **JDK 버전 안내**: 이 PC의 JDK는 **1.8**이라 Spring Boot **2.7.x**(Java 8 지원 마지막 라인)와 Gradle 7.6.4, Tomcat **9**(javax 기반)를 선택했습니다. Spring Boot 3.x는 JDK 17+, Tomcat 10+는 `jakarta` 패키지라 이 조합에서는 쓸 수 없습니다.

## 1. 로컬에서 먼저 확인

```powershell
.\gradlew.bat build
```

`build\libs\ROOT.war` 가 생기면 성공입니다. (`build\test-results\test\*.xml` 이 Jenkins가 읽는 테스트 리포트)

## 2. Tomcat 9 설치

1. https://tomcat.apache.org/download-90.cgi 에서 **Core → 64-bit Windows zip** 다운로드
2. `C:\apache-tomcat-9.0.xx` 처럼 경로에 공백/한글이 없는 곳에 압축 해제
3. `deploy.bat` 맨 위의 `TOMCAT_HOME` 을 그 경로로 수정
4. Tomcat은 JDK 8로 실행하므로 `JAVA_HOME` 이 JDK 8을 가리키는지 확인 (아니면 `deploy.bat`의 `TOMCAT_JAVA_HOME` 지정)
5. 수동 테스트: `bin\startup.bat` → http://localhost:8080 → `bin\shutdown.bat`

## 3. Jenkins를 Docker 없이 실행

> **중요**: 최신 Jenkins는 **JDK 21 이상**이 필요합니다. 이 PC의 JDK 8로는 Jenkins가 실행되지 않으므로, Jenkins 실행용 JDK 21을 **추가로** 설치하세요 (기존 JDK 8은 그대로 둡니다. 프로젝트 빌드/Tomcat은 JDK 8 사용).

1. JDK 21 설치 (예: Temurin 21 zip) → 예: `C:\jdk-21`
2. https://www.jenkins.io/download/ 에서 **Generic Java package (.war)** (LTS) 다운로드 → 예: `C:\jenkins\jenkins.war`
3. 실행 (포트 8081, Tomcat의 8080과 겹치지 않게):

```powershell
$env:JENKINS_HOME = "C:\jenkins\home"
C:\jdk-21\bin\java.exe -jar C:\jenkins\jenkins.war --httpPort=8081
```

4. 콘솔에 출력되는 **초기 관리자 비밀번호**를 복사 (`C:\jenkins\home\secrets\initialAdminPassword` 에도 있음)
5. http://localhost:8081 접속 (창을 닫으면 Jenkins도 종료됩니다)

## 4. Jenkins 처음 설정

1. **Unlock Jenkins**: 위 초기 비밀번호 입력
2. **Install suggested plugins** 선택 (Git, Pipeline, JUnit 등이 포함됨)
3. 관리자 계정 생성 → Jenkins URL은 `http://localhost:8081/` 그대로
4. **JDK 등록** (Jenkinsfile의 `jdk 'JDK8'`와 이름이 같아야 함):
   `Manage Jenkins → Tools → JDK installations → Add JDK`
   - Name: `JDK8`
   - *Install automatically* 체크 해제 → `JAVA_HOME`: JDK 8 설치 경로 (예: `C:\Program Files\Java\jdk1.8.0_361`)
5. **Git 확인**: PC에 Git이 설치되어 있으면 자동 인식됩니다 (`Manage Jenkins → Tools → Git installations`)

## 5. 파이프라인 Job 만들기 + GitHub 연결

1. 이 프로젝트를 GitHub에 push (`git remote add origin <URL>` → `git push -u origin main`)
2. Jenkins 첫 화면 **New Item** → 이름 `payment-demo` → **Pipeline** → OK
3. **Pipeline** 섹션에서:
   - Definition: **Pipeline script from SCM**
   - SCM: **Git**, Repository URL: GitHub 저장소 주소
   - (private 저장소면) Credentials → Add → Username + **Personal Access Token** (비밀번호 아님)
   - Branch Specifier: `*/main` (브랜치 이름이 다르면 맞게 수정)
   - Script Path: `Jenkinsfile`
4. 저장 → **Build Now**
5. 빌드 화면에서 확인:
   - **Stage View**: 각 단계의 성공/실패
   - **Test Result**: JUnit 리포트
   - **Build Artifacts**: `ROOT.war` 다운로드
6. 배포 확인 (PowerShell):

```powershell
curl.exe -X POST http://localhost:8080/api/payments/validate -H "Content-Type: application/json" -d "{\"amount\":10000}"
```

응답 예: `{"valid":true,"amount":10000,"fee":330,"total":10330}`

### 실패 시나리오도 꼭 연습해보기
- `PaymentServiceTest`의 기대값(예: 330)을 일부러 틀리게 수정 → push → Build Now → **Test 단계에서 실패하고 Deploy는 실행되지 않음**을 확인
- 되돌려서 push → 다시 성공

### (선택) push 하면 자동 빌드
로컬 PC의 Jenkins는 GitHub webhook을 받을 수 없으므로, Job 설정의 **Build Triggers → Poll SCM** 에 `H/2 * * * *` (2분마다 변경 확인)를 넣으면 됩니다.

## 6. 자주 막히는 곳

| 증상 | 원인/해결 |
|---|---|
| `Invalid tool ID JDK8` | 4번의 JDK 등록 이름이 `JDK8`인지 확인 |
| `gradlew.bat` 실행 실패 | Jenkins 계정/PATH에서 JDK 8 인식 여부 확인, 첫 실행은 Gradle 다운로드로 오래 걸림 |
| Deploy 단계 후 Tomcat이 죽음 | Jenkins가 하위 프로세스를 종료시킴. `deploy.bat`의 `BUILD_ID=dontKillMe`로 방지(이미 적용) |
| 8080 포트 충돌 | Tomcat `conf\server.xml`의 Connector 포트 변경 |
| 한글 깨짐 | `deploy.bat`은 UTF-8 + `chcp 65001` 사용 |

�ڵ� ���� �׽�Ʈ: Poll SCM Ȯ�ο�
