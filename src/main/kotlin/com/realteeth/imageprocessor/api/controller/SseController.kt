package com.realteeth.imageprocessor.api.controller

import com.realteeth.imageprocessor.api.sse.SseEmitterRegistry
import com.realteeth.imageprocessor.domain.service.JobService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

@Tag(name = "SSE", description = "실시간 알림 API")
@RestController
@RequestMapping("/api/sse")
class SseController(
    private val sseEmitterRegistry: SseEmitterRegistry,
    private val jobService: JobService
) {
    @Operation(summary = "SSE 구독", description = "username 기준으로 실시간 작업 완료 알림을 구독합니다")
    @GetMapping("/subscribe/{username}")
    fun subscribe(@PathVariable username: String): SseEmitter {
        val emitter = sseEmitterRegistry.register(username)

        jobService.getProcessingJobs(username).forEach { job ->
            emitter.send(
                SseEmitter.event()
                    .name("processing")
                    .data(job)
            )
        }

        return emitter
    }

    @Operation(summary = "SSE 구독 해제", description = "username 기준으로 SSE 연결을 종료합니다")
    @DeleteMapping("/subscribe/{username}")
    fun unsubscribe(
        @Parameter(description = "유저명") @PathVariable username: String
    ) {
        sseEmitterRegistry.unregister(username)
    }
}