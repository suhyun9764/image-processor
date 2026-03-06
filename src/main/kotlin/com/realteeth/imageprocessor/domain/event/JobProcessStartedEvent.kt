package com.realteeth.imageprocessor.domain.event

class JobProcessStartedEvent(
    val jobId: String,
    val usernames: List<String>
)