package com.realteeth.imageprocessor.domain.event

data class JobPollingResumedEvent(
    val imageId: String,
    val mockJobId: String
)