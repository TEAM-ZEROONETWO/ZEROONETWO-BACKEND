// 모니터링 프로필의 오류 응답과 요청 로그에서 민감한 원문이 제외되는지 확인한다.
package com.zeroonetwo.backend

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@SpringBootTest(properties = ["sentry.dsn=", "spring.jpa.hibernate.ddl-auto=create-drop"])
@ActiveProfiles("monitoring")
@Import(BackendApplicationTests.TestController::class)
@AutoConfigureMockMvc
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@ExtendWith(OutputCaptureExtension::class)
class MonitoringTests {
    @Test
    @WithMockUser
    fun `오류 상태와 소요 시간을 기록하고 요청과 예외 원문은 숨긴다`(
        @Autowired mvc: MockMvc,
        output: CapturedOutput,
    ) {
        val logger = LoggerFactory.getLogger("com.zeroonetwo.backend.common.internal.RequestSummary") as Logger
        val events = ListAppender<ILoggingEvent>()
        events.start()
        logger.addAppender(events)
        try {
            mvc.perform(get("/api/unexpected").param("secret", "private-value")).andExpect(status().isInternalServerError())
            val fields =
                events.list
                    .single()
                    .keyValuePairs
                    .associate { it.key to it.value }
            assertEquals("/api/unexpected", fields["route"])
            assertEquals(500, fields["status"])
            assertTrue(fields["durationMs"] is Long)
            assertFalse(fields.toString().contains("private-value"))
            assertTrue(output.all.contains("TestController.unexpected("))
            assertFalse(output.all.contains("internal details"))
            assertTrue(output.all.contains("Caused by: java.sql.SQLException"))
            assertFalse(output.all.contains("private query"))
            mvc.perform(get("/api/unavailable")).andExpect(status().isServiceUnavailable())
            assertTrue(output.all.contains("TestController.unavailable("))
            assertFalse(output.all.contains("점검 중"))
            mvc.perform(get("/api/conflict")).andExpect(status().isConflict())
            assertFalse(output.all.contains("TestController.conflict("))
            assertFalse(output.all.contains("Using generated security password"))
            mvc.perform(get("/actuator/prometheus")).andExpect(status().isNotFound())
        } finally {
            logger.detachAppender(events)
            events.stop()
        }
    }

    @Test
    @WithMockUser
    fun `인가 실패와 비동기 완료 시 최종 상태를 한 번만 기록한다`(
        @Autowired mvc: MockMvc,
    ) {
        val logger = LoggerFactory.getLogger("com.zeroonetwo.backend.common.internal.RequestSummary") as Logger
        val events = ListAppender<ILoggingEvent>()
        events.start()
        logger.addAppender(events)
        try {
            mvc.perform(get("/api/denied")).andExpect(status().isForbidden())
            val async = mvc.perform(get("/api/async/unexpected")).andReturn()
            mvc.perform(asyncDispatch(async)).andExpect(status().isInternalServerError())
            val statuses = events.list.map { event -> event.keyValuePairs.single { it.key == "status" }.value }
            assertEquals(listOf(403, 500), statuses)
        } finally {
            logger.detachAppender(events)
            events.stop()
        }
    }
}
