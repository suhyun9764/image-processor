package com.realteeth.imageprocessor.domain.event

interface JobEventPublisher {
    fun publishJobCreated(event : JobCreatedEvent)
    fun publishJobCompleted(event: JobCompletedEvent)
    fun publishJobProcessStartedEvent(event : JobProcessStartedEvent)
    fun publishJobPollingResumed(event: JobPollingResumedEvent)
}