# Lambda 모니터링

## 실행 설정

- Lambda에서 Spring MVC를 실행할 어댑터 또는 핸들러와 배포 설정은 이 저장소에 아직 없다. 아래 설정은 MVC 앱이 실행된 이후에 적용된다.
- 실행 프로필에 `monitoring`을 추가한다. 예를 들어 `SPRING_PROFILES_ACTIVE=monitoring`을 사용한다. 운영 DB에는 local 프로필을 사용하지 않는다.
- `MONITORING_SENTRY_DSN`은 배포 환경의 비밀 관리 기능으로 주입한다. 비우면 오류를 보내지 않는다. 외부 전송 시 Sentry로 HTTPS 통신이 가능해야 한다.
- Lambda 실행 역할에 CloudWatch Logs 기록 권한을 부여하고 로그 보존 기간을 정한다. 앱은 JSON을 표준 출력에 기록한다. 별도 관리 포트, 수집기, 로그 파일은 필요 없다.
- 현재 개발용 Basic 인증은 공개 배포 전에 교체한다. 모니터링 프로필에서는 기본 생성 비밀번호를 로그에 출력하지 않는다.

## 장애 확인

Lambda의 Invocations, Errors, Throttles, Duration과 API Gateway의 5xx를 함께 확인한다. 앱이 반환한 HTTP 500은 Lambda 호출 성공으로 집계될 수 있다. 함수가 시작되지 않은 요청은 앱 로그에 남지 않는다.

CloudWatch Logs Insights에서 다음 쿼리로 MVC 처리 시간을 확인한다. 경로는 매핑 패턴이고 본문과 쿼리 문자열은 기록하지 않는다. 필터에서 거절된 요청, 콜드 스타트, 응답 전송 시간은 이 집계에 포함되지 않는다.

```text
filter message = "http.request"
| stats count(*) as requests, pct(durationMs, 95) as p95 by bin(5m), route, status
```

공통 MVC 예외 처리기는 5xx 예외 발생 시 Sentry로 오류를 보내고 이벤트 ID가 반환되면 최대 500ms 동안 전송 완료를 기다린다. 응답 지연이 늘 수 있고 시간 초과 시 수신을 보장하지 않는다. 요청 정보와 예외 메시지는 이벤트에서 제외한다. 별도 Sentry 성능 추적은 켜지 않는다.

배포 후 테스트 환경에서 정상 호출, 의도한 500, 인증 거절을 재현해 API Gateway 지표, CloudWatch 로그, Sentry 수신을 대조한다. 알람과 Discord 연동은 별도 계정 설정이다.
