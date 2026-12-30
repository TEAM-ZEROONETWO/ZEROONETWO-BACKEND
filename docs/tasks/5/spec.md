# #5 Kotlin 전환 인수 조건

- JDK 25와 Spring MVC, JPA, Modulith 구성 및 패키지 경계를 유지한다. 운영 코드와 테스트를 Kotlin으로, Gradle 설정을 Kotlin DSL로 전환한다.
- 성공과 실패 모두 success, data, error를 포함한다. 빈 성공과 실패의 data, 성공의 error는 JSON null이다. 입력 누락과 유효성 오류, 인증 실패, 도메인 오류의 기존 HTTP 상태와 오류 코드를 보존한다.
- 기존 MockMvc 테스트로 인증 범위, 오류 디스패치, 응답 헤더, OpenAPI 공통 스키마와 개별 명세를 검증한다.
- 코루틴은 MVC 연동을 준비하고 테스트에서 비동기 응답을 검증한다. 업무 API와 DB 스키마는 추가하지 않는다.
- ktlint를 포함한 전체 빌드와 격리된 PostgreSQL 17 로컬 기동을 확인한다.
