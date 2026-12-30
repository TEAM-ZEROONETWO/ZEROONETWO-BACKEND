# #9 Lambda 모니터링 인수 조건과 검증 결과

- develop의 Boot 4.2.1, Modulith 2.2.0을 유지하고 springdoc 3.2.1, Spring AI 2.1.1을 적용한다.
- Lambda 온디맨드 실행에 맞춰 기존 Grafana 및 상시 수집기 구성을 CloudWatch 표준 출력과 Sentry 오류 보고로 대체한다. 관리 엔드포인트를 노출하지 않는다.
- JDK 25에서 `./gradlew clean build`로 ktlint와 기존 테스트 28건, 모의 AI 관측 1건, 모니터링 회귀 테스트 1건이 통과했다.
- PostgreSQL 17.12와 임시 MVC API로 Swagger UI와 OpenAPI 200, 미인증 요청 401, 인증 후 관리 경로 404, 공통 오류 500을 확인했다. 실행 JAR에서 JSON 응답 시간 로그를 확인했고 로컬 Sentry 수신기에 예외 유형이 전달되고 메시지 원문은 제외됐다.
- 독립 리뷰에서 생성 비밀번호 출력 위험을 확인해 monitoring 프로필에서 차단했다. MVC 진입 전 인증 실패는 요청 로그 집계에서 제외된다.
- Lambda 핸들러와 배포 정의는 포함하지 않는다. 실제 AWS 지표와 로그, Sentry Cloud 수신 및 알림은 배포 후 별도 검증한다.
