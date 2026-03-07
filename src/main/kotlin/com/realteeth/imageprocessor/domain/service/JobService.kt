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
import com.realteeth.imageprocessor.domain.event.JobPollingResumedEvent
import com.realteeth.imageprocessor.domain.event.JobProcessStartedEvent
import com.realteeth.imageprocessor.domain.repository.ImageRepository
import com.realteeth.imageprocessor.domain.repository.RequestRepository
import com.realteeth.imageprocessor.domain.repository.UserRepository
import org.springframework.dao.DataIntegrityViolationException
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
        val user = findUser(createJobRequest.userName)
        val imageId = sha256(createJobRequest.imageUrl)

        val image = try {
            findOrCreateImage(imageId, createJobRequest.imageUrl)
        } catch (e: DataIntegrityViolationException) {
            findImage(imageId)
        }

        saveRequestIfNotExists(user, image)
        publishCreateJobEvent(image, imageId, createJobRequest.userName)

        return image.toResponse()
    }

    @Transactional(readOnly = true)
    fun getJob(imageId: String): JobResponse =
        findImage(imageId).toResponse()

    @Transactional(readOnly = true)
    fun getJobs(username: String, pageable: Pageable): List<JobResponse> {
        val user = userRepository.findByUserName(username)
            ?: throw NoSuchElementException("User를 찾을 수 없습니다: $username")
        return imageRepository.findByUser(user, pageable)
            .content
            .map { it.toResponse() }
    }

    @Transactional(readOnly = true)
    fun getProcessingJobs(username: String): List<JobResponse> {
        val user = userRepository.findByUserName(username) ?: return emptyList()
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
        eventPublisher.publishJobProcessStartedEvent(
            JobProcessStartedEvent(jobId = imageId, usernames = findRequestUsernamesByImage(image))
        )
    }

    @Transactional
    fun completeJob(imageId: String, result: String) {
        val image = findImage(imageId)
        image.transitionTo(JobStatus.COMPLETED)
        image.result = result
        imageRepository.save(image)
        eventPublisher.publishJobCompleted(
            JobCompletedEvent(jobId = imageId, usernames = findRequestUsernamesByImage(image), status = JobStatus.COMPLETED, result = result)
        )
    }

    @Transactional
    fun failJob(imageId: String, errorMessage: String) {
        val image = findImage(imageId)
        image.transitionTo(JobStatus.FAILED)
        image.errorMessage = errorMessage
        imageRepository.save(image)
        eventPublisher.publishJobCompleted(
            JobCompletedEvent(jobId = imageId, usernames = findRequestUsernamesByImage(image), status = JobStatus.FAILED, result = null)
        )
    }

    @Transactional
    fun timeoutJob(imageId: String) {
        val image = findImage(imageId)
        image.transitionTo(JobStatus.TIMEOUT)
        imageRepository.save(image)
        eventPublisher.publishJobCompleted(
            JobCompletedEvent(imageId, JobStatus.TIMEOUT, findRequestUsernamesByImage(image), null)
        )
    }

    @Transactional
    fun retryJob(imageId: String): JobResponse {
        val image = findImage(imageId)
        when (image.status) {
            JobStatus.FAILED -> retryFailedJob(image, imageId)
            JobStatus.TIMEOUT -> retryTimeoutJob(image, imageId)
            JobStatus.SERVER_ERROR -> retryServerErrorJob(image, imageId)
            else -> throw IllegalStateException("FAILED, TIMEOUT 또는 SERVER_ERROR 상태인 작업만 재시도 가능합니다")
        }
        imageRepository.save(image)
        return image.toResponse()
    }

    @Transactional
    fun reExecution(imageId: String) {
        val image = findImage(imageId)
        if (image.status != JobStatus.PROCESSING) image.transitionTo(JobStatus.PROCESSING)
        imageRepository.save(image)
        eventPublisher.publishJobProcessStartedEvent(
            JobProcessStartedEvent(jobId = imageId, usernames = findRequestUsernamesByImage(image))
        )
    }

    @Transactional
    fun serverErrorJob(imageId: String, errorMessage: String) {
        val image = findImage(imageId)
        image.transitionTo(JobStatus.SERVER_ERROR)
        image.errorMessage = errorMessage
        imageRepository.save(image)

        eventPublisher.publishJobCompleted(
            JobCompletedEvent(
                jobId = imageId,
                usernames = findRequestUsernamesByImage(image),
                status = JobStatus.SERVER_ERROR,
                result = null
            )
        )
    }


    private fun retryFailedJob(image: Image, imageId: String) {
        image.transitionTo(JobStatus.PENDING)
        image.errorMessage = null
        image.completedAt = null
        eventPublisher.publishJobCreated(JobCreatedEvent(imageId, image.imageUrl))
    }

    private fun retryTimeoutJob(image: Image, imageId: String) {
        val mockJobId = image.mockJobId!!
        image.transitionTo(JobStatus.PENDING)
        eventPublisher.publishJobPollingResumed(JobPollingResumedEvent(imageId, mockJobId))
    }

    private fun findOrCreateImage(imageId: String, imageUrl: String): Image =
        imageRepository.findById(imageId).orElseGet {
            imageRepository.save(Image(id = imageId, imageUrl = imageUrl))
        }

    private fun saveRequestIfNotExists(user: User, image: Image) {
        try {
            requestRepository.findByUserAndImage(user, image)
                ?: requestRepository.save(Request(user = user, image = image))
        } catch (e: DataIntegrityViolationException) {
        }
    }

    private fun publishCreateJobEvent(image: Image, imageId: String, userName: String) {
        when (image.status) {
            JobStatus.PENDING -> eventPublisher.publishJobCreated(JobCreatedEvent(imageId, image.imageUrl))
            JobStatus.PROCESSING -> eventPublisher.publishJobProcessStartedEvent(
                JobProcessStartedEvent(jobId = imageId, usernames = listOf(userName))
            )
            else -> {}
        }
    }

    private fun retryServerErrorJob(image: Image, imageId: String) {
        image.transitionTo(JobStatus.PENDING)
        image.errorMessage = null
        image.mockJobId = null
        eventPublisher.publishJobCreated(JobCreatedEvent(imageId, image.imageUrl))
    }

    private fun findUser(userName: String): User =
        userRepository.findByUserName(userName) ?: userRepository.save(User(userName = userName))

    private fun findImage(imageId: String): Image =
        imageRepository.findById(imageId)
            .orElseThrow { NoSuchElementException("해당 작업을 찾을 수 없습니다") }

    private fun findRequestUsernamesByImage(image: Image): List<String> =
        requestRepository.findByImageWithUser(image).map { it.user.userName }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun Image.toResponse() = JobResponse(
        imageId = id,
        imageUrl = imageUrl,
        status = status,
        result = result,
        errorMessage = when (status) {
            JobStatus.SERVER_ERROR -> "서버 내부 오류가 발생했습니다"
            else -> errorMessage
        },
        createdAt = createdAt,
        updatedAt = updatedAt,
        completedAt = completedAt
    )
}