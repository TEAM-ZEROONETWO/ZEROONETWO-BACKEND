# 백엔드 모니터링

## 앱과 Alloy

로컬 PostgreSQL을 준비하고 같은 호스트의 두 프로세스에 다음 값을 설정한다. 비밀값은 저장소 밖에서 주입한다.

- 두 프로세스에 같은 절대 경로의 `MONITORING_LOG_FILE`을 지정한다. 앱이 쓸 수 있고 Alloy가 읽을 수 있어야 한다. 원본 파일은 접근을 제한한다.
- 앱에 `SPRING_SECURITY_USER_NAME`, `SPRING_SECURITY_USER_PASSWORD`를 지정하고 Alloy에 각각 같은 값의 `SCRAPE_USER`, `SCRAPE_PASSWORD`를 지정한다. 현재 개발용 Basic 계정은 일반 API에도 접근할 수 있다. 외부 배포 전에 전용 수집 권한을 분리한다.
- 앱의 `MONITORING_SENTRY_DSN`은 오류 수신 프로젝트 DSN이다. 비워 두면 전송하지 않는다. `TRACE_SAMPLE_RATE` 기본값은 0.1이며 로컬 검증에는 1을 사용한다.
- Alloy의 `PROM_URL`은 Grafana Cloud Remote Write URL, `LOKI_URL`은 Loki Push URL, `OTLP_URL`은 OTLP HTTP 기본 URL이다. 마지막 URL에는 /v1/traces를 붙이지 않는다. 각 서비스의 사용자 ID를 `PROM_USER`, `LOKI_USER`, `TEMPO_USER`에 넣는다. `GRAFANA_TOKEN`은 metrics:write, logs:write, traces:write 권한의 토큰이다.

저장소 루트에서 각각 실행한다. local 프로필은 격리된 개발 DB에서만 사용한다.

```sh
alloy validate monitoring/config.alloy
alloy run --storage.path="$HOME/.zeroonetwo-alloy" monitoring/config.alloy
```

```sh
./gradlew bootRun --args='--spring.profiles.active=local,monitoring'
curl -u "$SPRING_SECURITY_USER_NAME" http://127.0.0.1:9091/actuator/health
```

9091의 health와 prometheus만 노출한다. Alloy는 15초마다 수집하고 4318에서 HTTP 트레이스를 받는다. Loki에는 로그 수준, 로거, traceId만 전달한다. AI 프롬프트와 응답 기록은 켜지 않는다. Sentry는 Alloy를 거치지 않는다.

## 대시보드와 Discord

Terraform에 Grafana 스택 URL인 `GRAFANA_URL`, 서비스 계정 토큰 `GRAFANA_AUTH`, Prometheus 데이터 소스 UID `TF_VAR_prometheus_uid`, Discord 웹훅 `TF_VAR_discord_webhook`을 주입한다. 상태 파일에 웹훅이 저장될 수 있으므로 접근이 제한된 저장소에서 관리한다.

```sh
terraform -chdir=monitoring init
terraform -chdir=monitoring validate
terraform -chdir=monitoring plan
```

계획 확인 후 해당 스택에 적용하려면 `terraform -chdir=monitoring apply`를 실행한다. 웹훅은 Grafana의 연락처 테스트로 확인한다. 수집 중단 또는 5분간 5xx 3건 이상이 2분간 지속되는지 평가한다. 수집 중단은 외부 가용성 검사와 다르다. AI 패널은 관측 레지스트리를 연결한 ChatClient 호출 후 표시된다.

Grafana 공급자 4.57.0은 grafana_contact_point에 사용 중단 경고를 표시한다. Grafana 14로 전환하기 전에 grafana_apps_notifications_receiver_v1beta1 지원 여부와 기존 연락처 이전 절차를 확인한다.
