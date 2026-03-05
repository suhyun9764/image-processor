package com.realteeth.imageprocessor.api.controller

import com.realteeth.imageprocessor.api.dto.request.CreateJobRequest
import com.realteeth.imageprocessor.api.dto.response.JobResponse
import com.realteeth.imageprocessor.domain.service.JobService
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/jobs")
class JobController(
    private val jobService: JobService
) {
    @PostMapping
    fun createJob(@RequestBody request: CreateJobRequest): ResponseEntity<JobResponse> {
        val response = jobService.createJob(request)
        return ResponseEntity.ok(response)
    }

    @GetMapping("/{imageId}")
    fun getJob(@PathVariable imageId: String): ResponseEntity<JobResponse> {
        val response = jobService.getJob(imageId)
        return ResponseEntity.ok(response)
    }

    @GetMapping
    fun getImages(
        @RequestParam username: String,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "10") size: Int
    ): ResponseEntity<List<JobResponse>> {
        val pageable = PageRequest.of(page, size, Sort.by("createdAt").descending())
        val response = jobService.getJobs(username, pageable)
        return ResponseEntity.ok(response)
    }

}