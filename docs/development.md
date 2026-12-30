# 팀 영원이 백엔드 개발 가이드

로컬 실행은 [README](../README.md), 브랜치와 PR 규칙은 [AGENTS.md](../AGENTS.md)를 참고한다. Kotlin, JDK 25, Spring Boot 4, Spring Modulith와 JPA를 사용하며 버전은 [Gradle 설정](../build.gradle.kts)에서 확인한다.

## 변경 범위 정하기

관련 이슈와 기존 테스트를 확인한 뒤 다음 질문에 답할 수 있도록 완료 조건을 정리한다. 기능 ID가 있다면 이슈 번호와 함께 기록한다.

- 누가 어떤 상태에서 요청할 수 있는가?
- 성공하면 어떤 응답을 반환하고 어떤 데이터가 바뀌는가?
- 실패하면 무엇을 반환하고 어떤 상태를 보존해야 하는가?
- 같은 요청이 반복되거나 동시에 들어오면 어떻게 처리해야 하는가?

예를 들어 중복 등록을 막기로 했다면 동일한 요청 두 건을 동시에 보낸 뒤 응답 두 개와 실제 저장 건수를 모두 확인한다. 두 번째 요청을 성공으로 볼지 오류로 볼지는 합의한 계약에 따른다. 예시 화면만으로 정책을 확정하지 않는다.

## 기능별 패키지 구성

[애플리케이션 루트](../src/main/kotlin/com/zeroonetwo/backend) 바로 아래에 기능별 패키지를 둔다. 아래는 가상의 `com.zeroonetwo.backend.member` 모듈 예시다. 구현에 필요한 패키지만 만든다.

| 상대 경로 | 책임 |
| --- | --- |
| `member/` | 다른 모듈에 공개할 연산, 반환 타입과 이벤트 |
| `member/internal/api/` | HTTP 요청 검증, 컨트롤러와 응답 변환 |
| `member/internal/application/` | 유스케이스 실행 순서와 트랜잭션 경계 |
| `member/internal/domain/` | 업무 규칙과 상태 전이 |
| `member/internal/infrastructure/` | JPA 리포지토리와 외부 서비스 연동 |

다른 모듈은 `member`가 공개한 연산을 호출하거나 이벤트를 구독한다. 예를 들어 회원 상태를 조회하려면 공개된 조회 연산을 사용하고 내부 JPA 리포지토리나 엔티티에 의존하지 않는다.

`internal`은 패키지 이름이다. Kotlin의 `internal` 가시성은 컴파일 모듈 단위이므로 같은 Gradle 모듈 안의 기능 패키지 간 접근을 차단하지 않는다. 현재 모듈 경계를 검사하는 자동 테스트가 없으므로 새 의존성을 추가할 때 내부 패키지 참조와 모듈 간 순환을 직접 확인한다.

## Kotlin 작성 기준

- 생성자 주입과 `val`을 기본으로 사용한다. DTO에는 `data class`, JPA 엔티티에는 일반 클래스를 사용한다. JPA 기본 생성자와 프록시를 위한 설정은 Gradle에서 관리한다.
- Kotlin과 Gradle Kotlin DSL은 [EditorConfig](../.editorconfig)에 따라 스페이스 4칸으로 들여쓴다. 일반 함수는 lowerCamelCase로 작성하고, 테스트 함수는 백틱 안에 기대 동작을 한글로 작성한다.
- 필수 문자열은 `@field:NotBlank val name: String`으로 선언한다. 누락과 명시적 `null`로 발생한 Jackson의 `InvalidNullException`은 공통 예외 처리기가, 공백은 Bean Validation이 입력 오류(`40001`)로 처리한다.
- 필수 숫자와 불리언은 `@field:NotNull val count: Int?`, `@field:NotNull val enabled: Boolean?`처럼 선언하고 요청 본문에 `@Valid`를 붙인다. 누락과 `null`은 `40001`이고, `0`과 `false`는 유효하다. JSON 문법 오류와 변환할 수 없는 타입은 본문 오류(`40002`)로 구분한다.
- 데이터가 있는 성공은 `ApiResponse.success(data)`, 빈 성공은 `ApiResponse.empty()`로 만든다. 빈 성공과 실패는 `ApiResponse<Void?>`로 표현해 OpenAPI에서 일반 성공의 data에 null이 허용되지 않도록 한다.
- 외부 비동기 호출에는 `suspend`를 사용할 수 있다. 코루틴이 다른 스레드에서 재개되면 `SecurityContextHolder`와 MDC 값이 유지되지 않을 수 있다. 컨트롤러 파라미터로 `Principal`을 받아 사용자 ID를 먼저 추출하고 필요한 로그 값과 함께 명시적으로 전달한다.
- `suspend` 함수에는 JPA용 `@Transactional`을 붙이지 않는다. 외부 호출과 분리한 별도 서비스의 일반 함수에서 트랜잭션을 처리한다. MVC 테스트에서는 비동기 시작과 `asyncDispatch` 이후 응답을 모두 확인한다.
- `./gradlew ktlintFormat`으로 서식을 정리하고 `./gradlew ktlintCheck`로 검사한다. 전체 빌드에도 검사가 포함된다.

## API 변경

1. 요청 주체와 권한, 필수 필드, 필드 누락과 `null`의 차이, 성공·실패 응답 및 재시도 동작을 정한다.
2. [SecurityConfig](../src/main/kotlin/com/zeroonetwo/backend/SecurityConfig.kt)에서 접근 정책을 확인한다. 현재 Swagger UI와 OpenAPI 문서는 공개하며 그 외 요청에는 HTTP Basic 인증을 요구한다. 공개 범위를 변경하면 허용·거부 사례를 모두 테스트한다.
3. [BackendApplicationTests](../src/test/kotlin/com/zeroonetwo/backend/BackendApplicationTests.kt)의 MockMvc 사용법을 참고해 요청 검증, 상태 코드와 응답 본문을 확인한다. 상태가 바뀌는 요청은 실패 후 데이터가 의도대로 유지되는지도 확인한다.
4. 로컬 서버에서 [Swagger UI](http://localhost:8080/swagger-ui.html)를 열거나 `curl -fsS http://localhost:8080/v3/api-docs`로 springdoc이 생성한 경로와 스키마를 확인한다. 실제 응답과 다르면 DTO, 매핑, 문서와 테스트를 함께 점검한다.

## 데이터 변경

- [기본 설정](../src/main/resources/application.properties)에서 Hibernate의 스키마 변경 기본값은 `none`이다. [local 프로필](../src/main/resources/application-local.properties)은 `update`를 사용한다. 실행 전에 `DB_URL`이 개인 개발용 PostgreSQL을 가리키는지 확인한다.
- 현재 Flyway는 구성되어 있지 않다. 공유 환경의 스키마가 바뀌면 필요한 SQL과 적용 순서, 기존 데이터 처리, 이전 버전의 읽기·쓰기 호환성, 복구 방법을 PR에 기록한다. 로컬 자동 갱신 결과만으로 공유 환경의 변경을 완료했다고 판단하지 않는다.
- 현재 통합 테스트는 데이터 소스를 H2로 교체하고 스키마를 생성·삭제한다. `DB_URL`만 바꿔도 이 테스트는 H2를 사용한다. PostgreSQL 전용 쿼리나 제약 조건, 잠금과 동시성은 격리된 PostgreSQL 17에서 별도로 재현하고 최종 저장 상태까지 확인한다.

## 검증과 기록

저장소 루트에서 변경 범위에 맞는 검사를 실행한다.

| 확인할 내용 | 방법 |
| --- | --- |
| 업무 규칙과 상태 전이 | 해당 기능의 단위 테스트를 실행한다. |
| API 문서 공개, POST 인증 성공·실패 및 오류 응답 보존 | `./gradlew test --tests '*BackendApplicationTests'` |
| 전체 빌드와 자동 테스트 | `./gradlew build` |
| PostgreSQL 연결과 실제 HTTP 응답 | [로컬 실행 방법](../README.md)을 따라 서버를 시작하고 변경한 요청을 보낸다. |

`develop`, `main`, `release/*` 대상 PR에서는 [CI](../.github/workflows/ci.yml)가 전체 빌드와 PostgreSQL 17 연결 상태의 서버 시작을 자동으로 확인한다. 실패하면 Actions 실행 화면의 로그와 `reports` 아티팩트에서 원인을 찾는다. 요청별 PostgreSQL 동작은 검사하지 않으므로 위 방법으로 직접 확인한다.

실행 방법이나 환경 변수가 바뀌면 README를, 패키지 구조나 검증 방법이 바뀌면 이 가이드를 갱신한다. 여러 기능에 영향을 주는 결정은 관련 이슈나 PR에 배경, 선택 이유와 재검토 조건을 남긴다.
