package com.realteeth.imageprocessor.domain.service

import com.realteeth.imageprocessor.api.dto.request.CreateJobRequest
import com.realteeth.imageprocessor.api.dto.response.JobExecutionResponse
import com.realteeth.imageprocessor.api.dto.response.JobResponse
import com.realteeth.imageprocessor.domain.entity.Job
import com.realteeth.imageprocessor.domain.entity.JobExecution
import com.realteeth.imageprocessor.domain.entity.User
import com.realteeth.imageprocessor.domain.enums.JobStatus
import com.realteeth.imageprocessor.domain.event.JobCompletedEvent
import com.realteeth.imageprocessor.domain.event.JobCreatedEvent
import com.realteeth.imageprocessor.domain.event.JobEventPublisher
import com.realteeth.imageprocessor.domain.repository.JobExecutionRepository
import com.realteeth.imageprocessor.domain.repository.JobRepository
import com.realteeth.imageprocessor.domain.repository.UserRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.MessageDigest
import java.time.LocalDateTime

@Service
class JobService(
    private val jobRepository: JobRepository,
    private val userRepository: UserRepository,
    private val jobExecutionRepository: JobExecutionRepository,
    private val eventPublisher: JobEventPublisher
) {
    @Transactional
    fun createJob(createJobRequest: CreateJobRequest): JobResponse {
        var userName = createJobRequest.userName
        var imageUrl = createJobRequest.imageUrl
        val user = userRepository.findByUserName(userName) ?: userRepository.save(User(userName = userName))

        val imageUrlHash = sha256(imageUrl)

        jobRepository.findByImageUrlHash(imageUrlHash)?.let {
            return it.toResponse(emptyList())
        }

        val job = jobRepository.save(
            Job(
                user = user,
                imageUrl = imageUrl,
                imageUrlHash = imageUrlHash
            )
        )

        val jobId = job.id!!

        eventPublisher.publishJobCreated(
            JobCreatedEvent(jobId, job.imageUrl)
        )
        return job.toResponse(emptyList());
    }

    @Transactional
    fun startExecution(jobId: String, mockJobId: String) {
        val job = findJob(jobId)
        job.transitionTo(JobStatus.PROCESSING)
        jobRepository.save(job)
        jobExecutionRepository.save(
            JobExecution(job = job, mockJobId = mockJobId)
        )
    }

    @Transactional
    fun completeJob(jobId: String, result: String) {
        val job = findJob(jobId)
        job.transitionTo(JobStatus.COMPLETED)
        jobRepository.save(job)

        val execution = jobExecutionRepository.findTopByJobOrderByExecutedAtDesc(job)!!
        execution.result = result
        execution.updatedAt = LocalDateTime.now()
        jobExecutionRepository.save(execution)

        eventPublisher.publishJobCompleted(
            JobCompletedEvent(jobId = jobId, status = JobStatus.COMPLETED, result = result)
        )
    }

    @Transactional
    fun failJob(jobId: String, errorMessage: String) {
        val job = findJob(jobId)
        job.transitionTo(JobStatus.FAILED)
        jobRepository.save(job)

        val execution = jobExecutionRepository.findTopByJobOrderByExecutedAtDesc(job)!!
        execution.errorMessage = errorMessage
        execution.updatedAt = LocalDateTime.now()
        jobExecutionRepository.save(execution)

        eventPublisher.publishJobCompleted(
            JobCompletedEvent(jobId = jobId, status = JobStatus.FAILED, result = null)
        )
    }

    private fun findJob(jobId: String): Job {
        return jobRepository.findById(jobId)
            .orElseThrow { NoSuchElementException("해당 작업을 찾을 수 없습니다") }
    }


    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun Job.toResponse(executions : List<JobExecution>) = JobResponse(
        jobId = id!!,
        username = user.userName,
        imageUrl = imageUrl,
        status = status,
        createdAt = createdAt,
        updatedAt = updatedAt,
        completedAt = completedAt,
        executions = executions.map { it.toExecutionResponse() }
    )

    private fun JobExecution.toExecutionResponse() = JobExecutionResponse(
        mockJobId = mockJobId,
        result = result,
        errorMessage = errorMessage,
        executedAt = executedAt,
        updatedAt = updatedAt
    )
}