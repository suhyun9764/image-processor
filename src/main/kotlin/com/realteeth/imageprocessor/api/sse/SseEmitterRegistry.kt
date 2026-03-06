package com.realteeth.imageprocessor.api.sse

import com.realteeth.imageprocessor.domain.enums.JobStatus
import com.realteeth.imageprocessor.domain.event.JobCompletedEvent
import com.realteeth.imageprocessor.domain.event.JobProcessStartedEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

@Component
class SseEmitterRegistry(
    private val sessionStore: SseSessionStore
) {

    fun register(username: String): SseEmitter {
        return sessionStore.register(username)
    }

    fun unregister(username: String) {
        sessionStore.unregister(username)
    }

    @EventListener
    fun onJobCompleted(event: JobCompletedEvent) {
        event.usernames.forEach { username ->
            sessionStore.send(
                username, "job-completed", mapOf(
                    "imageId" to event.jobId,
                    "status" to event.status,
                    "result" to event.result
                )
            )
        }
    }

    @EventListener
    fun onJobProcessStarted(event: JobProcessStartedEvent) {
        event.usernames.forEach { username ->
            sessionStore.send(
                username, "job-process-started", mapOf(
                    "imageId" to event.jobId,
                    "status" to JobStatus.PROCESSING
                )
            )
        }
    }
}