# ZEROONETWO-BACKEND

Kotlin 2.3.21과 JDK 25 기반의 Spring Boot MVC 프로젝트입니다. Gradle Kotlin DSL을 사용하며 Kotlin 컴파일러는 Gradle이 설치합니다. 코드 작성 기준과 ktlint 사용법은 [개발 가이드](docs/development.md#kotlin-작성-기준)를 참고하세요.

## 로컬 실행 방법

JDK 25를 설치하고 Docker를 시작한 뒤 프로젝트 루트에서 실행

```sh
./gradlew build
docker compose up -d --wait postgres
./gradlew bootRun --args='--spring.profiles.active=local'
```

- [Swagger UI](http://localhost:8080/swagger-ui.html)와 [OpenAPI JSON](http://localhost:8080/v3/api-docs)은 인증 없이 열 수 있습니다.
- 그 외 요청에는 HTTP Basic 인증이 필요. 개발용 기본 계정은 `user`이며 비밀번호는 서버 시작 로그에 출력.
- 현재 HTTP Basic은 로컬 개발용입니다. CSRF 보호가 꺼져 있어 브라우저가 Basic 인증 정보를 자동 전송하면 위험하므로 외부에 배포하기 전에 `Authorization: Bearer <JWT>` 인증으로 교체하세요.

## PostgreSQL 17

IntelliJ에서는 PostgreSQL을 시작한 뒤 실행 구성에서 `BackendApplication (local)`을 선택하고 실행. 이 구성은 Gradle의 `bootRun`에 `local` 프로필을 전달. 로컬 프로필에서는 Hibernate가 테이블을 자동으로 생성·갱신. 기본 설정은 스키마를 변경하지 않음.

- 외부 DB에는 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`를 지정. 개발용 인증 정보는 로컬에서만 사용.
- `docker compose stop postgres`로 DB를 중지해도 볼륨에 데이터가 유지

## 모니터링

기본 실행에서는 관리 엔드포인트와 Sentry 전송을 끈다. Lambda에서 CloudWatch용 JSON 로그와 Sentry 오류 및 성능 추적를 사용하려면 [모니터링 설정](monitoring/README.md)에 따라 `monitoring` 프로필을 추가한다. Spring AI는 ChatClient만 포함하며 제공자별 모델과 키는 별도로 구성한다.
