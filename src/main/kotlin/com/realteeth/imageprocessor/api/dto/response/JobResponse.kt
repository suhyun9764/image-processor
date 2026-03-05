package com.realteeth.imageprocessor.api.dto.response

import com.realteeth.imageprocessor.domain.enums.JobStatus
import java.time.LocalDateTime

data class JobResponse(
    val jobId: String,
    val username: String,
    val imageUrl: String,
    val status: JobStatus,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime,
    val completedAt: LocalDateTime?,
    val executions : List<JobExecutionResponse>
)