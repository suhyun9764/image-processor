package com.realteeth.imageprocessor.api.dto.response

import com.realteeth.imageprocessor.domain.enums.JobStatus
import java.time.LocalDateTime

data class JobResponse(
    val imageId: String,
    val imageUrl: String,
    val status: JobStatus,
    val result: String?,
    val errorMessage: String?,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime,
    val completedAt: LocalDateTime?
)