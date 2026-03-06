package com.realteeth.imageprocessor.domain.event

import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

@Component
class ApplicationJobEventPublisher(
    private val eventPublisher: ApplicationEventPublisher
) : JobEventPublisher {
    override fun publishJobCreated(event: JobCreatedEvent) {
        eventPublisher.publishEvent(event)
    }

    override fun publishJobCompleted(event: JobCompletedEvent) {
        eventPublisher.publishEvent(event)
    }

    override fun publishJobProcessStartedEvent(event: JobProcessStartedEvent) {
        eventPublisher.publishEvent(event)
    }

    override fun publishJobPollingResumed(event: JobPollingResumedEvent) {
        eventPublisher.publishEvent(event)
    }
}