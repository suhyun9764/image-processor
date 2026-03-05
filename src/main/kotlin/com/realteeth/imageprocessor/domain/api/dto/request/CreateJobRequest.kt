package com.realteeth.imageprocessor.domain.api.dto.request

data class CreateJobRequest(
    val userName: String,
    val imageUrl: String
)