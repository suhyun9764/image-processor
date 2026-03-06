package com.realteeth.imageprocessor.domain.service

import com.realteeth.imageprocessor.api.dto.request.CreateJobRequest
import com.realteeth.imageprocessor.api.dto.response.JobResponse
import com.realteeth.imageprocessor.domain.entity.Image
import com.realteeth.imageprocessor.domain.entity.Request
import com.realteeth.imageprocessor.domain.entity.User
import com.realteeth.imageprocessor.domain.enums.JobStatus
import com.realteeth.imageprocessor.domain.event.JobCompletedEvent
import com.realteeth.imageprocessor.domain.event.JobCreatedEvent
import com.realteeth.imageprocessor.domain.event.JobEventPublisher
import com.realteeth.imageprocessor.domain.event.JobProcessStartedEvent
import com.realteeth.imageprocessor.domain.repository.ImageRepository
import com.realteeth.imageprocessor.domain.repository.RequestRepository
import com.realteeth.imageprocessor.domain.repository.UserRepository
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.MessageDigest

@Service
class JobService(
    private val imageRepository: ImageRepository,
    private val userRepository: UserRepository,
    private val requestRepository: RequestRepository,
    private val eventPublisher: JobEventPublisher
) {
    @Transactional
    fun createJob(createJobRequest: CreateJobRequest): JobResponse {
        var userName = createJobRequest.userName
        var imageUrl = createJobRequest.imageUrl
        val user = userRepository.findByUserName(userName) ?: userRepository.save(User(userName = userName))

        val imageId = sha256(imageUrl)

        val image = imageRepository.findById(imageId).orElseGet {
            imageRepository.save(
                Image(
                    id = imageId,
                    imageUrl = createJobRequest.imageUrl
                )
            )
        }

        requestRepository.findByUserAndImage(user,image)
            ?: requestRepository.save(Request(user = user, image = image))

        when (image.status) {
            JobStatus.PENDING -> {
                eventPublisher.publishJobCreated(
                    JobCreatedEvent(imageId, image.imageUrl)
                )
            }
            JobStatus.PROCESSING -> {
                eventPublisher.publishJobProcessStartedEvent(
                    JobProcessStartedEvent(
                        jobId = imageId,
                        usernames = listOf(userName)
                    )
                )
            }
            else -> {}
        }

        return image.toResponse();
    }

    @Transactional(readOnly = true)
    fun getJob(imageId: String): JobResponse {
        val image = findImage(imageId)
        return image.toResponse()
    }

    @Transactional(readOnly = true)
    fun getJobs(username: String, pageable: Pageable): List<JobResponse> {
        val user = userRepository.findByUserName(username)
            ?: throw NoSuchElementException("User를 찾을 수 없습니다: $username")
        return requestRepository.findByUser(user, pageable)
            .content
            .map { it.image.toResponse() }
    }

    @Transactional(readOnly = true)
    fun getProcessingJobs(username: String): List<JobResponse> {
        val user = userRepository.findByUserName(username)
            ?: return emptyList()
        return requestRepository.findByUser(user)
            .filter { it.image.status == JobStatus.PROCESSING }
            .map { it.image.toResponse() }
    }


    @Transactional
    fun startExecution(imageId: String, mockJobId: String) {
        val image = findImage(imageId)
        image.transitionTo(JobStatus.PROCESSING)
        image.mockJobId = mockJobId
        imageRepository.save(image)

        val usernames = requestRepository.findByImage(image).map { it.user.userName }

        eventPublisher.publishJobProcessStartedEvent(
            JobProcessStartedEvent(
                jobId = imageId,
                usernames = usernames
            )
        )
    }

    @Transactional
    fun completeJob(imageId: String, result: String) {
        val image = findImage(imageId)
        image.transitionTo(JobStatus.COMPLETED)
        image.result = result
        imageRepository.save(image)

        val usernames = requestRepository.findByImage(image).map { it.user.userName }

        eventPublisher.publishJobCompleted(
            JobCompletedEvent(
                jobId = imageId,
                usernames = usernames,
                status = JobStatus.COMPLETED,
                result = result
            )
        )
    }
    @Transactional
    fun failJob(imageId: String, errorMessage: String) {
        val image = findImage(imageId)
        image.transitionTo(JobStatus.FAILED)
        image.errorMessage = errorMessage
        imageRepository.save(image)

        val usernames = requestRepository.findByImage(image).map { it.user.userName }

        eventPublisher.publishJobCompleted(
            JobCompletedEvent(
                jobId = imageId,
                usernames = usernames,
                status = JobStatus.FAILED,
                result = null
            )
        )
    }


    private fun findImage(imageId: String): Image {
        return imageRepository.findById(imageId)
            .orElseThrow { NoSuchElementException("해당 작업을 찾을 수 없습니다") }
    }


    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }


    private fun Image.toResponse() = JobResponse(
        imageId = id,
        imageUrl = imageUrl,
        status = status,
        result = result,
        errorMessage = errorMessage,
        createdAt = createdAt,
        updatedAt = updatedAt,
        completedAt = completedAt
    )

}