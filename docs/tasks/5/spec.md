# #5 Kotlin 전환 인수 조건

- JDK 25와 Spring MVC, JPA, Modulith 구성 및 패키지 경계를 유지한다. 운영 코드와 테스트를 Kotlin으로, Gradle 설정을 Kotlin DSL로 전환한다.
- 성공과 실패 모두 success, data, error를 포함한다. 빈 성공과 실패의 data, 성공의 error는 JSON null이다. 입력 누락과 유효성 오류, 인증 실패, 도메인 오류의 기존 HTTP 상태와 오류 코드를 보존한다.
- 기존 MockMvc 테스트로 인증 범위, 오류 디스패치, 응답 헤더, OpenAPI 공통 스키마와 개별 명세를 검증한다.
- 코루틴은 MVC 연동을 준비하고 테스트에서 비동기 응답을 검증한다. 업무 API와 DB 스키마는 추가하지 않는다.
- ktlint를 포함한 전체 빌드와 격리된 PostgreSQL 17 로컬 기동을 확인한다.

## 검증 결과

- 기존 Java 테스트 18건을 전환 전과 Kotlin 운영 코드 적용 후에 실행해 모두 통과했다. 성공 응답의 data에 null이 허용되던 OpenAPI 회귀를 수정하고 객체와 배열 스키마를 검증했다.
- Kotlin 전환 후 `./gradlew clean build`에서 ktlint와 테스트 19건이 통과했다. 비동기 테스트는 테스트 전용 컨트롤러를 사용한다.
- 격리한 PostgreSQL 17.10에서 local 프로필로 실행 JAR을 기동했다. Swagger UI 200, OpenAPI의 ApiFailure, 미인증 요청 401과 오류 코드 40101을 확인했다.
- 독립 코드 리뷰에서 기능 회귀 지적은 없었다. CI와 배포는 실행하지 않았다.

## 리뷰 반영 후 재검증

- 테스트 DTO의 name은 누락과 명시적 null 모두 HTTP 400과 코드 40001을 반환한다. OpenAPI에는 필수 문자열로 표시된다. 새 코루틴 테스트 경로 3개를 제외한 MockMvc OpenAPI JSON은 Java 버전과 일치했다.
- HTTP Basic 인증 후 코루틴이 재개됐을 때 성공 응답, 도메인 오류(409), 내부 정보가 숨겨진 서버 오류(500)를 확인했다. 빈 응답의 Void? 유지 근거를 코드에 기록했다.
- `./gradlew --offline clean build`에서 ktlint와 테스트 22건이 통과했다. 독립 리뷰에서 추가 지적은 없었다.

## PR 6 팀 리뷰 반영

- 수정 전에는 테스트 응답의 `isDone`이 OpenAPI에 없었고, 기본값과 `@JsonSetter`를 제거한 필수 문자열에 null을 보내면 `40002`가 반환됐다.
- 수정 후 실제 응답과 OpenAPI의 `isDone` 이름이 일치하고, `id`와 `isDone`만 필수로 표시된다. 필수 문자열·숫자·불리언의 누락과 null은 `40001`, 잘못된 JSON과 숫자로 변환할 수 없는 값은 `40002`로 확인했다.
- JDK 25에서 `./gradlew clean build`로 ktlint와 H2 기반 테스트 28건을 모두 통과했다. 독립 리뷰에서 추가 지적은 없었다.
