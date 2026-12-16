# 학습 정리: Jenkins로 배포 자동화하기

이 문서는 프로젝트를 직접 돌려 본 뒤, "무엇이 어떤 역할인지"를 다시 짚어 보기 위한 정리입니다.

## 1. 한 장 요약

```
개발자 PC                GitHub              Jenkins (8081)                    Tomcat (8080)
─────────                ──────              ──────────────                    ─────────────
git push  ───────────▶  main 브랜치  ◀─────  2분마다 새 커밋 확인 (Poll SCM)
                                              │ 새 커밋 발견 → 빌드 시작
                                              ▼
                                        1 Checkout  코드 내려받기
                                        2 Build     ROOT.war 만들기
                                        3 Test      JUnit 실행 ── 실패하면 여기서 중단
                                        4 Archive   WAR를 Jenkins에 보관
                                        5 Deploy    deploy.bat ────────────▶  WAR 교체 + 재시작
                                        6 Health Check  API 호출로 응답 확인 ◀───┘ (실패하면 빌드 실패)
```

**수동 배포와 비교**

| 수동 (회사) | Jenkins |
|---|---|
| 내 PC에서 ROOT.war 빌드 | Build 단계가 대신 함 |
| 테스트는 기억나면 실행 | Test 단계가 매번 강제 실행, 실패하면 배포 차단 |
| 서버에 WAR 업로드 | deploy.bat이 복사 |
| Tomcat shutdown → startup | deploy.bat이 수행 |
| "누가 언제 뭘 올렸지?" | 빌드 번호, 커밋, 보관된 WAR로 추적 |

## 2. 파일별 역할

| 파일 | 한 줄 설명 | 언제 건드리나 |
|---|---|---|
| `build.gradle` | 빌드 설정. WAR 이름을 `ROOT.war`로 고정 | 라이브러리 추가, 버전 변경 |
| `gradlew.bat`, `gradle/wrapper/` | Gradle을 설치 안 해도 빌드되게 해 주는 도구 | 거의 안 건드림 |
| `PaymentService.java` | 금액 검증, 수수료 계산 (핵심 로직) | 비즈니스 규칙 변경 |
| `PaymentController.java` | `POST /api/payments/validate` 요청을 받는 입구 | API 변경 |
| `PaymentApplication.java` | 시작점. 외부 Tomcat에 올리려면 `SpringBootServletInitializer` 상속 필요 | 거의 안 건드림 |
| `src/test/...` | 자동 검증용 테스트 | 기능을 바꿀 때 같이 수정 |
| `Jenkinsfile` | Jenkins가 읽는 "작업 순서서" | 배포 절차 변경 |
| `deploy.bat` | WAR를 Tomcat에 올리고 재시작 | Tomcat 경로 변경 |
| `.gitattributes` | 줄바꿈 규칙(.bat은 CRLF, gradlew는 LF) | 거의 안 건드림 |

## 3. Jenkinsfile 단계별 해설

- **`agent any`**: 어느 노드에서 돌릴지. 지금은 이 PC 하나뿐이라 any.
- **`tools { jdk 'JDK8' }`**: Jenkins 설정(Manage Jenkins → Tools)에 등록한 JDK 이름을 쓴다. Jenkins는 JDK 21로 돌지만 이 프로젝트는 JDK 8로 빌드하기 위함.
- **Checkout**: `checkout scm`. Job에 연결한 GitHub 저장소의 코드를 workspace(`C:\jenkins\home\workspace\payment-demo`)로 받음.
- **Build**: `gradlew.bat clean bootWar -x test`. 테스트는 빼고 WAR만 만든다. (테스트를 따로 돌려야 결과가 단계별로 보임)
- **Test**: `gradlew.bat test`. 하나라도 실패하면 Gradle이 오류 코드를 반환 → 단계 실패 → **뒤 단계는 자동으로 건너뜀**. `post { always { junit ... } }`는 성공/실패와 무관하게 테스트 리포트를 수집해서 Jenkins 화면의 Test Result에 보여 준다.
- **Archive**: `archiveArtifacts`. WAR를 Jenkins가 보관. 빌드 화면에서 내려받을 수 있어서 롤백 때 쓴다.
- **Deploy**: `deploy.bat`. Tomcat 종료 → 기존 ROOT 삭제 → WAR 복사 → Tomcat 시작.
- **Health Check**: 배포 직후 `POST /api/payments/validate`를 5초 간격으로 최대 2분간 호출해 `"valid":true`가 올 때까지 기다린다. 끝내 못 받으면 빌드가 실패한다.
  - 왜 필요한가: `deploy.bat`이 끝났다는 것과 서비스가 실제로 응답한다는 것은 다르다. Tomcat 기동에 10~20초가 걸리고, 앱이 기동에 실패해도 배포 스크립트는 성공으로 끝난다.
  - `waitUntil`: 블록이 true를 돌려줄 때까지 반복. `timeout`: 전체 대기 한도. `bat(returnStatus: true)`: 명령이 실패해도 예외 대신 종료 코드를 돌려줘서 재시도 판단에 쓴다.
  - 한계: 실패를 **알려 줄 뿐 자동 롤백은 하지 않는다**. 롤백은 사람이 아래 절차로 한다.
- **`post { success/failure }`**: 파이프라인이 끝난 뒤 메시지 출력.

## 4. deploy.bat이 하는 일 (4단계)

1. `shutdown.bat`으로 Tomcat 종료 (꺼져 있으면 연결 실패 로그가 나오지만 정상)
2. `webapps\ROOT` 폴더와 옛 `ROOT.war` 삭제 (안 지우면 옛 버전이 남을 수 있음)
3. 새 WAR를 `webapps\ROOT.war`로 복사
4. `startup.bat`으로 Tomcat 시작

특이한 부분 두 가지:
- `ping -n 6 127.0.0.1 >nul`: 5초 대기용. Jenkins 같은 비대화형 환경에서는 `timeout` 명령이 실패하기 때문.
- `BUILD_ID=dontKillMe`: Jenkins는 빌드가 끝나면 그 빌드가 띄운 프로세스를 정리한다. 이 값을 주면 Tomcat이 살아남는다.

## 5. 직접 겪은 문제와 원인 (면접용 이야기)

| 상황 | 원인 | 해결 |
|---|---|---|
| 빌드 #1 실패: `gradlew.bat` 인식 못 함 | Jenkins를 띄운 셸에 `NoDefaultCurrentDirectoryInExePath=1`이 있었고 Jenkins가 물려받음. cmd가 현재 폴더에서 배치 파일을 안 찾음 | Jenkinsfile에서 `.\gradlew.bat`처럼 경로를 명시 |
| Jenkins가 안 뜸 | 최신 Jenkins LTS는 Java 21 이상 필요 (이 PC는 JDK 8) | JDK 21을 따로 설치해 Jenkins만 그걸로 실행, 프로젝트와 Tomcat은 JDK 8 유지 |
| Tomcat 시작 실패 | `JAVA_HOME` 미설정 | `deploy.bat`의 `TOMCAT_JAVA_HOME`에 JDK 8 경로 지정 |
| 빌드 #3 실패 (일부러) | 테스트 기대값을 틀리게 수정 | Test에서 멈추고 Deploy 안 됨, 이전 버전이 계속 서비스됨을 확인 |

**교훈**: "내 PC에서 되는데 Jenkins에서 안 된다"는 대부분 환경(PATH, JDK, 환경 변수, 작업 폴더) 차이다. 콘솔 로그에서 에러 직전 명령을 먼저 확인하는 습관이 중요하다.

## 6. 용어 사전

- **Job**: Jenkins가 실행하는 작업 단위. 여기서는 `payment-demo`.
- **Pipeline**: 여러 단계(stage)를 순서대로 실행하는 Job 방식. 순서는 Jenkinsfile에 코드로 적는다.
- **workspace**: Jenkins가 코드를 내려받아 빌드하는 폴더.
- **artifact**: 빌드 결과물. 여기서는 `ROOT.war`.
- **Poll SCM**: Jenkins가 주기적으로 저장소를 확인해 변경 시 빌드하는 방식. (webhook은 GitHub가 Jenkins에게 먼저 알려 주는 방식인데, 로컬 PC에서는 받을 수 없어서 Poll을 사용)
- **CI/CD**: CI(통합 시 자동 빌드, 테스트), CD(자동 배포).

## 7. 롤백 절차 (직접 연습한 내용)

배포한 버전에 문제가 있을 때의 대응 순서. 핵심은 **서버를 먼저 복구하고, 코드는 그다음에 바로잡는 것**이다.

연습 시나리오: 수수료율을 3.3%에서 5%로 바꾼 커밋(테스트도 같이 수정해서 통과)이 배포되어 `fee`가 330이 아닌 500으로 나가는 상황.

1. **문제 확인**: API 호출 결과가 기대와 다름 (`"fee":500`).
2. **서버 복구 (임시 조치, 빠르게)**: Jenkins에 보관된 마지막 정상 빌드의 `ROOT.war`를 내려받아 직접 배포한다.
   ```powershell
   .\deploy.bat "C:\Users\사용자\Downloads\ROOT.war"
   ```
   Jenkins 없이도 WAR 파일만 있으면 되돌릴 수 있다. Archive 단계가 WAR를 보관하는 이유.
3. **복구 확인**: 같은 API를 다시 호출해 `"fee":330`인지 확인.
4. **코드 바로잡기 (근본 조치)**: 서버만 되돌리면 GitHub 코드는 여전히 문제 버전이라 다음 push 때 다시 배포된다. `git revert`로 되돌리는 커밋을 만들어 push한다.
   ```powershell
   git revert --no-edit <문제 커밋 해시>
   git push
   ```
   `revert`는 이력을 지우지 않고 "되돌리는 변경"을 새 커밋으로 남긴다. 누가 언제 무엇을 바꿨다 되돌렸는지가 기록으로 남는다.
5. **정식 배포**: push를 Jenkins가 감지해 빌드, 테스트, 배포, 헬스체크를 거쳐 정상 버전을 배포한다.

**주의할 점**
- 롤백(2~3번)은 Tomcat만 바꾼다. 4~5번을 빼먹으면 다음 배포에서 사고가 반복된다.
- 어느 빌드가 정상이었는지 알아야 하므로, 빌드 이력의 커밋 메시지와 번호가 중요하다.
- 테스트를 통과해도 비즈니스 오류는 배포될 수 있다. 그래서 테스트와 별도로 헬스체크, 롤백 수단이 필요하다.

## 8. 다시 켤 때 (PC를 재부팅했다면)

Jenkins:
```powershell
$env:JENKINS_HOME = "C:\jenkins\home"
C:\jdk-21\bin\java.exe -jar C:\jenkins\jenkins.war --httpPort=8081
```

Tomcat은 Jenkins가 배포할 때 자동으로 켜 준다. 수동으로 켜려면 `C:\apache-tomcat-9.0.125\bin\startup.bat` (먼저 `JAVA_HOME`을 JDK 8로 지정).

## 9. 면접 설명 (3~4줄)

1. **무엇을**: 개발자가 직접 하던 ROOT.war 빌드, 서버 업로드, Tomcat 재시작을 Jenkins 파이프라인(Checkout → Build → Test → Archive → Deploy)으로 자동화했습니다. push하면 Jenkins가 감지해서 끝까지 알아서 진행합니다.
2. **왜**: 수동 배포는 단계 누락, 잘못된 파일 업로드 같은 실수가 나기 쉽고 담당자마다 방식이 달라 재현이 어렵습니다. 같은 절차가 매번 실행되도록 코드로 만들었습니다.
3. **품질 게이트**: 테스트를 배포 앞에 두어, 실패하면 배포가 자동 중단되게 했습니다. 일부러 테스트를 깨뜨려 이전 버전이 계속 서비스되는 것을 확인했습니다.
4. **추적과 롤백**: 빌드마다 WAR를 보관해 어떤 커밋이 배포됐는지 추적하고, 문제가 생기면 이전 WAR로 먼저 서버를 복구한 뒤 `git revert`로 코드를 바로잡습니다. 배포 직후에는 헬스체크로 서비스가 실제로 응답하는지 확인합니다.

## 10. 다음에 해볼 것

- 헬스체크 **실패 경로** 확인: Jenkinsfile의 포트를 일부러 틀리게 바꿔 2분 뒤 빌드가 실패하는지 보기 (확인 후 revert)
- 헬스체크 실패 시 이전 WAR로 **자동 롤백**하는 `post { failure { ... } }` 추가
- 문서만 바뀐 커밋은 배포를 건너뛰는 조건 추가
- 별도 에이전트(노드)에서 빌드 돌려 보기
