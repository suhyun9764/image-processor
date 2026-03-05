package com.realteeth.imageprocessor.api.controller

import com.realteeth.imageprocessor.api.dto.request.CreateJobRequest
import com.realteeth.imageprocessor.api.dto.response.JobResponse
import com.realteeth.imageprocessor.domain.service.JobService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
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

//    @GetMapping("/{jobId}")
//    fun getJob(@PathVariable jobId: String): ResponseEntity<JobResponse> {
//        val response = jobService.getJob(jobId)
//        return ResponseEntity.ok(response)
//    }

}