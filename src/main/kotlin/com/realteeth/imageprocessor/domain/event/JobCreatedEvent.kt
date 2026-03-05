package com.realteeth.imageprocessor.domain.event

data class JobCreatedEvent(
    val jobId: String,
    val imageUrl: String
)