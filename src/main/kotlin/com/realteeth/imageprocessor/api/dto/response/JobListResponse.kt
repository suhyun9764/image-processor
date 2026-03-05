package com.realteeth.imageprocessor.api.dto.response

data class JobListResponse(
    val jobs: List<JobResponse>,
    val totalCount: Long,
    val page: Int,
    val size: Int
)