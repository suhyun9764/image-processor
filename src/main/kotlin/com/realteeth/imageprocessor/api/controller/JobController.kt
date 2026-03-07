package com.realteeth.imageprocessor.api.controller

import com.realteeth.imageprocessor.api.dto.request.CreateJobRequest
import com.realteeth.imageprocessor.api.dto.response.JobResponse
import com.realteeth.imageprocessor.domain.service.JobService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@Tag(name = "Image Processing", description = "이미지 처리 API")
@RestController
@RequestMapping("/api/jobs")
class JobController(
    private val jobService: JobService
) {
    @Operation(summary = "이미지 처리 요청", description = "이미지 URL을 받아 비동기 처리를 요청합니다")
    @PostMapping
    fun createJob(@RequestBody request: CreateJobRequest): ResponseEntity<JobResponse> {
        val response = jobService.createJob(request)
        return ResponseEntity.ok(response)
    }

    @Operation(summary = "이미지 처리 상태 조회", description = "imageId로 처리 상태를 조회합니다")
    @GetMapping("/{imageId}")
    fun getJob(
        @Parameter(description = "이미지 URL의 SHA-256 해시값")
        @PathVariable imageId: String
    ): ResponseEntity<JobResponse> {
        val response = jobService.getJob(imageId)
        return ResponseEntity.ok(response)
    }

    @Operation(summary = "유저별 이미지 목록 조회", description = "유저가 요청한 이미지 처리 목록을 조회합니다")
    @GetMapping
    fun getImages(
        @Parameter(description = "유저명") @RequestParam username: String,
        @Parameter(description = "페이지 번호 (0부터 시작)") @RequestParam(defaultValue = "0") page: Int,
        @Parameter(description = "페이지 크기") @RequestParam(defaultValue = "10") size: Int
    ): ResponseEntity<List<JobResponse>> {
        val pageable = PageRequest.of(page, size, Sort.by("createdAt").descending())
        val response = jobService.getJobs(username, pageable)
        return ResponseEntity.ok(response)
    }

    @Operation(summary = "작업 재시도", description = "FAILED 또는 TIMEOUT 상태인 작업을 재시도합니다")
    @PostMapping("/{imageId}/retry")
    fun retryJob(
        @Parameter(description = "작업 ID (image hash)") @PathVariable imageId: String
    ): ResponseEntity<JobResponse> {
        val response = jobService.retryJob(imageId)
        return ResponseEntity.ok(response)
    }
}