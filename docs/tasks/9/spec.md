# #9 모니터링 인수 조건

- develop의 Boot 4.2.1과 Modulith 2.2.0을 유지하고 springdoc 3.2.1과 Spring AI 2.1.1을 적용한다.
- 외부 계정 없이 기본 빌드와 테스트가 통과하고 기존 인증과 OpenAPI 계약을 유지한다.
- monitoring 프로필에서 관리 포트를 로컬로 제한하고 메트릭, 구조화 로그, 트레이스와 서버 예외 전달을 검증한다.
- Grafana Cloud 수집, 대시보드, Discord 알림은 로컬 설정 검증과 실제 계정 수신을 구분한다.

## 로컬 검증

- JDK 25에서 clean build와 ktlint, 기존 테스트 28건 및 AI 관측 테스트 1건이 통과했다.
- PostgreSQL 17.12와 임시 모의 API로 문서 200, 관리 포트 미인증 401, 인증 후 health와 prometheus 200, 서버 오류 500을 확인했다.
- Alloy 1.23.0을 앱보다 먼저 실행하고 로컬 수신기에서 Prometheus, Loki, OTLP 요청과 별도 Sentry 이벤트를 확인했다. 예외 메시지를 로컬 로그에서 제거하고 로그 파일 생성 지연에 대응했다.
- Terraform fmt와 validate를 통과했다. Discord 연락처 리소스의 사용 중단 경고가 있다. 실제 Cloud 계정과 Discord 전송, CI 및 배포는 확인하지 않았다.
