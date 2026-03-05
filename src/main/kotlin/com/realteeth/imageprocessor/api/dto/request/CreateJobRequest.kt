package com.realteeth.imageprocessor.api.dto.request

data class CreateJobRequest(
    val userName: String,
    val imageUrl: String
)