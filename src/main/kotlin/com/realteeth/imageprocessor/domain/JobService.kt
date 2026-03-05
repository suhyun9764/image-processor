package com.realteeth.imageprocessor.domain

import com.realteeth.imageprocessor.domain.api.dto.request.CreateJobRequest
import com.realteeth.imageprocessor.domain.api.dto.response.JobResponse
import com.realteeth.imageprocessor.domain.entity.Job
import com.realteeth.imageprocessor.domain.entity.User
import com.realteeth.imageprocessor.domain.repository.JobRepository
import com.realteeth.imageprocessor.domain.repository.UserRepository
import jakarta.transaction.Transactional
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import java.security.MessageDigest

@Service
class JobService(
    private val jobRepository: JobRepository,
    private val userRepository: UserRepository,
    private val eventPublisher: ApplicationEventPublisher
) {
    @Transactional
    fun createJob(createJobRequest: CreateJobRequest): JobResponse {
        var userName = createJobRequest.userName
        var imageUrl = createJobRequest.imageUrl
        val user = userRepository.findByUserName(userName) ?: userRepository.save(User(userName = userName))

        val imageUrlHash = sha256(imageUrl)

        jobRepository.findByImageUrlHash(imageUrlHash)?.let {
            return it.toResponse()
        }

        val job = jobRepository.save(
            Job(
                user = user,
                imageUrl = imageUrl,
                imageUrlHash = imageUrlHash
            )
        )

        eventPublisher.publishEvent(JobCreatedEvent(job.id, job.imageUrl))
        return job.toResponse();
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun Job.toResponse() = JobResponse(
        jobId = id,
        username = user.userName,
        imageUrl = imageUrl,
        status = status,
        createdAt = createdAt,
        updatedAt = updatedAt,
        completedAt = completedAt
    )
}

data class JobCreatedEvent(val jobId: String, val imageUrl : String)