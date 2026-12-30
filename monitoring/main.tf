# Grafana Cloud에 서비스 대시보드와 Discord 알림을 구성한다.
terraform {
  required_providers {
    grafana = {
      source  = "grafana/grafana"
      version = "~> 4.0"
    }
  }
}

variable "prometheus_uid" { type = string }
variable "discord_webhook" {
  type      = string
  sensitive = true
}

resource "grafana_folder" "backend" {
  title = "ZEROONETWO"
}

resource "grafana_contact_point" "discord" {
  name = "zeroonetwo-discord"
  discord {
    url = var.discord_webhook
  }
}

locals {
  panels = [
    { title = "초당 요청", expr = "sum(rate(http_server_requests_seconds_count{job=\"zeroonetwo\"}[5m]))", unit = "reqps" },
    { title = "응답 시간 P95", expr = "histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{job=\"zeroonetwo\"}[5m])))", unit = "s" },
    { title = "5분간 서버 오류", expr = "sum(increase(http_server_requests_seconds_count{job=\"zeroonetwo\",status=~\"5..\"}[5m])) or vector(0)", unit = "short" },
    { title = "DB 연결 대기", expr = "sum(hikaricp_connections_pending{job=\"zeroonetwo\"})", unit = "short" },
    { title = "JVM 힙 사용량", expr = "sum(jvm_memory_used_bytes{job=\"zeroonetwo\",area=\"heap\"})", unit = "bytes" },
    { title = "AI 평균 호출 시간", expr = "sum(rate(spring_ai_chat_client_seconds_sum{job=\"zeroonetwo\"}[5m])) / sum(rate(spring_ai_chat_client_seconds_count{job=\"zeroonetwo\"}[5m]))", unit = "s" }
  ]
}

resource "grafana_dashboard" "backend" {
  folder = grafana_folder.backend.uid
  config_json = jsonencode({
    title         = "ZEROONETWO Backend"
    schemaVersion = 39
    refresh       = "30s"
    panels = [for i, p in local.panels : {
      id          = i + 1
      type        = "timeseries"
      title       = p.title
      datasource  = { type = "prometheus", uid = var.prometheus_uid }
      gridPos     = { x = i % 2 * 12, y = floor(i / 2) * 8, w = 12, h = 8 }
      targets     = [{ refId = "A", expr = p.expr }]
      fieldConfig = { defaults = { unit = p.unit }, overrides = [] }
    }]
  })
}

resource "grafana_rule_group" "backend" {
  name             = "zeroonetwo"
  folder_uid       = grafana_folder.backend.uid
  interval_seconds = 60
  dynamic "rule" {
    for_each = {
      "백엔드 메트릭 수집 중단"   = "1 - min(up{job=\"zeroonetwo\"})"
      "5분간 서버 오류 3건 이상" = "(${local.panels[2].expr}) >= bool 3"
    }
    content {
      name           = rule.key
      condition      = "B"
      for            = "2m"
      no_data_state  = "Alerting"
      exec_err_state = "Error"
      notification_settings {
        contact_point = grafana_contact_point.discord.name
      }
      data {
        ref_id         = "A"
        datasource_uid = var.prometheus_uid
        relative_time_range {
          from = 300
          to   = 0
        }
        model = jsonencode({ refId = "A", expr = rule.value, instant = true, range = false })
      }
      data {
        ref_id         = "B"
        datasource_uid = "__expr__"
        relative_time_range {
          from = 0
          to   = 0
        }
        model = jsonencode({ refId = "B", type = "math", expression = "$A > 0", datasource = { type = "__expr__", uid = "__expr__" } })
      }
    }
  }
}
