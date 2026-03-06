package com.realteeth.imageprocessor.domain.event

import com.realteeth.imageprocessor.domain.enums.JobStatus

data class JobCompletedEvent(
    val jobId: String,
    val status: JobStatus,
    val usernames: List<String>,
    val result: String?
)