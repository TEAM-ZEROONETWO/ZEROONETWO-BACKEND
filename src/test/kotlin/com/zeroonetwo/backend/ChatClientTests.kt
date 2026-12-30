// 외부 모델 없이 ChatClient 호출과 관측 이벤트 생성을 검증한다.
package com.zeroonetwo.backend

import io.micrometer.core.instrument.observation.DefaultMeterObservationHandler
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.micrometer.observation.ObservationRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.ai.chat.client.ChatClient
import org.springframework.ai.chat.messages.AssistantMessage
import org.springframework.ai.chat.model.ChatModel
import org.springframework.ai.chat.model.ChatResponse
import org.springframework.ai.chat.model.Generation

class ChatClientTests {
    @Test
    fun `모의 호출을 한 번 기록한다`() {
        val meters = SimpleMeterRegistry()
        val registry = ObservationRegistry.create()
        registry.observationConfig().observationHandler(DefaultMeterObservationHandler.builder(meters).build())
        val model = ChatModel { ChatResponse(listOf(Generation(AssistantMessage("ok")))) }
        val client = ChatClient.create(model, registry)
        val reply =
            client
                .prompt()
                .user("test")
                .call()
                .content()
        assertEquals("ok", reply)
        assertEquals(1L, meters.get("spring.ai.chat.client").timer().count())
    }
}
