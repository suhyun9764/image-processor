package com.realteeth.imageprocessor.api.dto.response

import com.realteeth.imageprocessor.domain.enums.JobStatus
import java.time.LocalDateTime

data class JobExecutionResponse(
    val mockJobId: String?,
    val result: String?,
    val errorMessage: String?,
    val executedAt: LocalDateTime,
    val updatedAt: LocalDateTime
)