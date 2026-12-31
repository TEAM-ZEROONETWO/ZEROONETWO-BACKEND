# Lambda 모니터링

## 실행 설정

- Lambda에서 Spring MVC를 실행할 어댑터 또는 핸들러와 배포 설정은 이 저장소에 아직 없다. 아래 설정은 MVC 앱이 실행된 이후에 적용된다.
- 실행 프로필에 `monitoring`을 추가한다. 예를 들어 `SPRING_PROFILES_ACTIVE=monitoring`을 사용한다. 운영 DB에는 local 프로필을 사용하지 않는다.
- `MONITORING_SENTRY_DSN`은 배포 환경의 비밀 관리 기능으로 주입한다. 비우면 오류를 보내지 않는다. 외부 전송 시 Sentry로 HTTPS 통신이 가능해야 한다.
- Lambda 실행 역할에 CloudWatch Logs 기록 권한을 부여하고 로그 보존 기간을 정한다. 앱은 JSON을 표준 출력에 기록한다. 별도 관리 포트, 수집기, 로그 파일은 필요 없다.
- 현재 개발용 Basic 인증은 공개 배포 전에 교체한다. 모니터링 프로필에서는 기본 생성 비밀번호를 로그에 출력하지 않는다.

## 장애 확인

Lambda의 Invocations, Errors, Throttles, Duration과 API Gateway의 5xx를 함께 확인한다. 앱이 반환한 HTTP 500은 Lambda 호출 성공으로 집계될 수 있다. 함수가 시작되지 않은 요청은 앱 로그에 남지 않는다.

CloudWatch Logs Insights에서 다음 쿼리로 보안 필터를 포함한 앱 처리 시간을 확인한다. MVC 매핑 전에 인증이 거절되면 경로를 `unknown`으로 기록한다. 원본 URL, 본문과 쿼리 문자열은 기록하지 않는다. 콜드 스타트와 Lambda 호출 제한은 AWS 지표에서 별도로 확인한다.

```text
filter message = "http.request"
| stats count(*) as requests, pct(durationMs, 95) as p95 by bin(5m), route, status
```

## Sentry 성능 추적

`MONITORING_SENTRY_DSN`과 다음 Spring 프로필을 함께 지정한다. 환경은 Lambda 함수 이름에서 추정하지 않는다.

| 환경 | SPRING_PROFILES_ACTIVE | MVC 트랜잭션 수집률 |
|---|---|---|
| 로컬 | local,monitoring | 0% |
| 개발 | dev,monitoring | 100% |
| 스테이징 | staging,monitoring | 10% |
| 운영 | prod,monitoring | 10% |
| 시연 | demo,monitoring | 100% |

`monitoring`만 지정하면 운영 기준을 사용한다. 여러 환경을 함께 켜면 local, prod, staging, demo, dev 순으로 우선한다. local은 개발 DB에서만 사용한다. 성능 샘플링은 오류 수집률에 영향을 주지 않는다.

스테이징 부하 테스트는 운영과 같은 비율로 수집하되 Sentry의 `staging` 환경으로 구분한다.

Sentry Spring 자동 추적으로 MVC 매핑 패턴과 일치하는 트랜잭션만 보낸다. 요청 본문, 헤더, 예외 메시지와 하위 스팬의 설명 및 부가 데이터는 제외한다. 경로 값이나 프롬프트는 사용자 정의 스팬의 작업 이름에 넣지 않는다.

오류 이벤트에는 동일 요청의 추적 식별자를 유지한다. 권한 거부와 일반적인 인증 실패는 오류 보고에서 제외하고 인증·인가 서비스 장애는 유지한다. 5xx 로그에는 메시지를 제외하고 원인 체인을 최대 10단계, 예외별 최대 64프레임까지 기록한다.

동기 및 비동기 디스패치 종료 시 오류 또는 성능 이벤트가 있으면 전송을 최대 500ms 기다린다. 샘플링되지 않은 정상 요청은 기다리지 않는다. Lambda 동결이나 시간 초과가 발생하면 수신을 보장하지 않는다. 실제 어댑터 배포 후 함수 반환 전 수신 여부와 응답 지연을 확인한다.

기존 CloudWatch 알람과 메일 알림은 유지한다. 배포 후 정상 호출, 5xx, 인증 거절을 재현해 API Gateway 지표, CloudWatch 로그, Sentry 수신을 대조한다.
