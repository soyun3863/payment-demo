// Jenkins 파이프라인 정의 파일 (Declarative Pipeline).
// Jenkins Job이 이 파일을 읽어 아래 단계를 순서대로 실행한다.
// Windows 에이전트이므로 sh 대신 bat 을 사용한다.
pipeline {
    // 어느 Jenkins 노드에서 실행할지. any = 아무 노드(현재는 이 PC 하나)
    agent any

    // Jenkins > Manage Jenkins > Tools 에 등록한 JDK 이름('JDK8').
    // Jenkins 자체는 JDK 21+로 돌지만, 이 프로젝트는 JDK 8로 빌드한다.
    tools {
        jdk 'JDK8'
    }

    options {
        timestamps()                                   // 콘솔 로그에 시간 표시
        buildDiscarder(logRotator(numToKeepStr: '10')) // 최근 10개 빌드만 보관
    }

    stages {

        // 1단계: 소스 가져오기. Job에 연결한 Git 저장소의 코드를 workspace로 내려받는다.
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        // 2단계: 컴파일 + WAR 패키징. 테스트는 다음 단계에서 따로 돌려 결과를 분리해서 본다.
        // 결과물: build\libs\ROOT.war
        stage('Build') {
            steps {
                bat '.\\gradlew.bat clean bootWar -x test --no-daemon'
            }
        }

        // 3단계: JUnit 테스트 실행. 하나라도 실패하면 이 단계가 실패하고
        // 파이프라인이 중단되므로 Deploy 단계로 넘어가지 않는다.
        stage('Test') {
            steps {
                bat '.\\gradlew.bat test --no-daemon'
            }
            post {
                // 성공/실패와 관계없이 항상 리포트를 수집 → 빌드 화면의 "Test Result" 에서 확인
                always {
                    junit 'build/test-results/test/*.xml'
                }
            }
        }

        // 4단계: 빌드된 ROOT.war 를 Jenkins에 보관(fingerprint). 빌드 화면에서 다운로드 가능.
        // 나중에 "그때 배포한 WAR" 를 다시 꺼내 롤백할 때 쓸 수 있다.
        stage('Archive') {
            steps {
                archiveArtifacts artifacts: 'build/libs/ROOT.war', fingerprint: true
            }
        }

        // 5단계: 로컬 Tomcat에 배포. deploy.bat 이 WAR 복사 + Tomcat 재시작을 수행한다.
        // (기존의 수동 작업: shutdown → WAR 교체 → startup 을 자동화한 것)
        stage('Deploy') {
            steps {
                bat '.\\deploy.bat build\\libs\\ROOT.war'
            }
        }

        // 6단계: 헬스체크. "배포 스크립트가 끝났다" 와 "서비스가 실제로 떠서 응답한다" 는 다르다.
        // Tomcat 기동에 10~20초가 걸리므로 5초 간격으로 최대 2분까지 API를 호출해본다.
        // 끝까지 정상 응답({"valid":true})이 없으면 이 단계가 실패 → 빌드 FAILURE 로 표시된다.
        // (주의: 자동 롤백은 하지 않는다. 실패하면 사람이 이전 WAR 로 롤백한다.)
        stage('Health Check') {
            steps {
                timeout(time: 2, unit: 'MINUTES') {
                    waitUntil(initialRecurrencePeriod: 5000) {
                        script {
                            // returnStatus: 명령이 실패해도 예외 대신 종료 코드(0=성공)를 돌려준다
                            def rc = bat(returnStatus: true, script: '''@curl.exe --fail --silent --max-time 5 -X POST http://localhost:8080/api/payments/validate -H "Content-Type: application/json" -d "{\\"amount\\":10000}" | findstr /C:"\\"valid\\":true"''')
                            return rc == 0   // true 면 통과, false 면 5초 후 재시도
                        }
                    }
                }
            }
        }
    }

    // 파이프라인 전체 종료 후 처리
    post {
        success { echo '배포 성공: http://localhost:8080/api/payments/validate (POST)' }
        failure { echo '파이프라인 실패: 콘솔 로그와 Test Result 를 확인하세요.' }
    }
}
