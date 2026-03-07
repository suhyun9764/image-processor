package com.realteeth.imageprocessor.domain.service

import com.realteeth.imageprocessor.api.dto.request.CreateJobRequest
import com.realteeth.imageprocessor.domain.entity.Image
import com.realteeth.imageprocessor.domain.entity.Request
import com.realteeth.imageprocessor.domain.entity.User
import com.realteeth.imageprocessor.domain.enums.JobStatus
import com.realteeth.imageprocessor.domain.event.JobCreatedEvent
import com.realteeth.imageprocessor.domain.event.JobEventPublisher
import com.realteeth.imageprocessor.domain.repository.ImageRepository
import com.realteeth.imageprocessor.domain.repository.RequestRepository
import com.realteeth.imageprocessor.domain.repository.UserRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.assertThrows
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import java.util.*
import kotlin.test.Test

class JobServiceTest {

    private val imageRepository = mockk<ImageRepository>()
    private val userRepository = mockk<UserRepository>()
    private val requestRepository = mockk<RequestRepository>(relaxed = true)
    private val jobEventPublisher = mockk<JobEventPublisher>(relaxed = true)

    private val jobService = JobService(
        imageRepository = imageRepository,
        userRepository = userRepository,
        requestRepository = requestRepository,
        eventPublisher = jobEventPublisher
    )

    private val testUser = User(userName = "testUser")
    private val testImage = Image(
        id = "abc123",
        imageUrl = "https://example.com/image.jpg"
    )

    @Test
    fun `새로운 Image 생성 후 이벤트 발행`() {
        every { userRepository.findByUserName("testUser") } returns testUser
        every { imageRepository.findById(any()) } returns Optional.empty()
        every { imageRepository.save(any()) } returns testImage
        every { requestRepository.save(any()) } returns mockk()

        val result = jobService.createJob(
            CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg")
        )

        assertEquals("abc123", result.imageId)
        assertEquals(JobStatus.PENDING, result.status)
        verify { jobEventPublisher.publishJobCreated(any<JobCreatedEvent>()) }
    }

    @Test
    fun `신규 유저면 유저 생성 후 Job 생성`() {
        // given
        every { userRepository.findByUserName("newUser") } returns null
        every { userRepository.save(any()) } returns testUser
        every { imageRepository.findById(any()) } returns Optional.empty()
        every { imageRepository.save(any()) } returns testImage
        every { requestRepository.save(any()) } returns mockk()

        // when
        jobService.createJob(
            CreateJobRequest(userName = "newUser", imageUrl = "https://example.com/image.jpg")
        )

        // then
        verify { userRepository.save(any()) }
    }

    @Test
    fun `이미 존재하는 Image면 재사용하고 이벤트 발행 안함`() {
        // given
        val completedImage = Image(
            id = "abc123",
            imageUrl = "https://example.com/image.jpg",
            status = JobStatus.COMPLETED
        )
        every { userRepository.findByUserName("testUser") } returns testUser
        every { imageRepository.findById(any()) } returns Optional.of(completedImage)
        every { requestRepository.save(any()) } returns mockk()

        // when
        val result = jobService.createJob(
            CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg")
        )

        // then
        assertEquals(JobStatus.COMPLETED, result.status)
        verify(exactly = 0) { imageRepository.save(any()) }
        verify(exactly = 0) { jobEventPublisher.publishJobCreated(any()) }
    }

    @Test
    fun `startExecution 성공 시 PROCESSING으로 전이`() {
        // given
        every { imageRepository.findById("abc123") } returns Optional.of(testImage)
        every { imageRepository.save(any()) } returns testImage

        // when
        jobService.startExecution("abc123", "mock-job-1")

        // then
        assertEquals(JobStatus.PROCESSING, testImage.status)
        assertEquals("mock-job-1", testImage.mockJobId)
    }

    @Test
    fun `허용되지 않는 상태 전이 시 예외 발생`() {
        // given
        val completedImage = Image(
            id = "abc123",
            imageUrl = "https://example.com/image.jpg",
            status = JobStatus.COMPLETED
        )
        every { imageRepository.findById("abc123") } returns Optional.of(completedImage)

        // then
        assertThrows<IllegalStateException> {
            jobService.startExecution("abc123", "mock-job-1")
        }
    }

    @Test
    fun `completeJob 성공 시 COMPLETED로 전이`() {
        // given
        val processingImage = Image(
            id = "abc123",
            imageUrl = "https://example.com/image.jpg",
            status = JobStatus.PROCESSING
        )
        every { imageRepository.findById("abc123") } returns Optional.of(processingImage)
        every { imageRepository.save(any()) } returns processingImage

        // when
        jobService.completeJob("abc123", "result-data")

        // then
        assertEquals(JobStatus.COMPLETED, processingImage.status)
        assertEquals("result-data", processingImage.result)
    }

    @Test
    fun `failJob 성공 시 FAILED로 전이`() {
        // given
        val processingImage = Image(
            id = "abc123",
            imageUrl = "https://example.com/image.jpg",
            status = JobStatus.PROCESSING
        )
        every { imageRepository.findById("abc123") } returns Optional.of(processingImage)
        every { imageRepository.save(any()) } returns processingImage

        // when
        jobService.failJob("abc123", "오류 발생")

        // then
        assertEquals(JobStatus.FAILED, processingImage.status)
        assertEquals("오류 발생", processingImage.errorMessage)
    }

    @Test
    fun `imageId로 Image 조회 성공`() {
        // given
        every { imageRepository.findById("abc123") } returns Optional.of(testImage)

        // when
        val result = jobService.getJob("abc123")

        // then
        assertEquals("abc123", result.imageId)
        assertEquals(JobStatus.PENDING, result.status)
    }

    @Test
    fun `존재하지 않는 imageId 조회 시 예외 발생`() {
        // given
        every { imageRepository.findById("non-exist") } returns Optional.empty()

        // then
        assertThrows<NoSuchElementException> {
            jobService.getJob("non-exist")
        }
    }

    @Test
    fun `유저별 Image 목록 조회 성공`() {
        // given
        every { userRepository.findByUserName("testUser") } returns testUser
        every { imageRepository.findByUser(testUser, any()) } returns PageImpl(listOf(testImage))

        // when
        val result = jobService.getJobs("testUser", PageRequest.of(0, 10))

        // then
        assertEquals(1, result.size)
    }

    @Test
    fun `존재하지 않는 유저 목록 조회 시 예외 발생`() {
        // given
        every { userRepository.findByUserName("unknown") } returns null

        // then
        assertThrows<NoSuchElementException> {
            jobService.getJobs("unknown", PageRequest.of(0, 10))
        }
    }

    @Test
    fun `timeoutJob 성공 시 TIMEOUT으로 전이`() {
        // given
        val processingImage = Image(
            id = "abc123",
            imageUrl = "https://example.com/image.jpg",
            status = JobStatus.PROCESSING
        )
        every { imageRepository.findById("abc123") } returns Optional.of(processingImage)
        every { imageRepository.save(any()) } returns processingImage

        // when
        jobService.timeoutJob("abc123")

        // then
        assertEquals(JobStatus.TIMEOUT, processingImage.status)
    }

    @Test
    fun `retryJob FAILED 상태에서 PENDING으로 전이 후 이벤트 발행`() {
        // given
        val failedImage = Image(
            id = "abc123",
            imageUrl = "https://example.com/image.jpg",
            status = JobStatus.FAILED
        )
        every { imageRepository.findById("abc123") } returns Optional.of(failedImage)
        every { imageRepository.save(any()) } returns failedImage

        // when
        val result = jobService.retryJob("abc123")

        // then
        assertEquals(JobStatus.PENDING, result.status)
        verify { jobEventPublisher.publishJobCreated(any<JobCreatedEvent>()) }
    }

    @Test
    fun `retryJob TIMEOUT 상태에서 PENDING으로 전이 후 폴링 재개 이벤트 발행`() {
        // given
        val timeoutImage = Image(
            id = "abc123",
            imageUrl = "https://example.com/image.jpg",
            status = JobStatus.TIMEOUT,
            mockJobId = "mock-job-1"
        )
        every { imageRepository.findById("abc123") } returns Optional.of(timeoutImage)
        every { imageRepository.save(any()) } returns timeoutImage

        // when
        val result = jobService.retryJob("abc123")

        // then
        assertEquals(JobStatus.PENDING, result.status)
        verify { jobEventPublisher.publishJobPollingResumed(any()) }
    }

    @Test
    fun `retryJob COMPLETED 상태에서 예외 발생`() {
        // given
        val completedImage = Image(
            id = "abc123",
            imageUrl = "https://example.com/image.jpg",
            status = JobStatus.COMPLETED
        )
        every { imageRepository.findById("abc123") } returns Optional.of(completedImage)

        // then
        assertThrows<IllegalStateException> {
            jobService.retryJob("abc123")
        }
    }

    @Test
    fun `PROCESSING 중인 이미지 요청 시 ProcessStarted 이벤트 발행`() {
        // given
        val processingImage = Image(
            id = "abc123",
            imageUrl = "https://example.com/image.jpg",
            status = JobStatus.PROCESSING
        )
        every { userRepository.findByUserName("testUser") } returns testUser
        every { imageRepository.findById(any()) } returns Optional.of(processingImage)
        every { requestRepository.findByUserAndImage(any(), any()) } returns mockk()

        // when
        jobService.createJob(
            CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg")
        )

        // then
        verify { jobEventPublisher.publishJobProcessStartedEvent(any()) }
    }

    @Test
    fun `getProcessingJobs 유저의 PROCESSING 중인 작업만 반환`() {
        // given
        val processingImage = Image(
            id = "abc123",
            imageUrl = "https://example.com/image.jpg",
            status = JobStatus.PROCESSING
        )
        val completedImage = Image(
            id = "def456",
            imageUrl = "https://example.com/image2.jpg",
            status = JobStatus.COMPLETED
        )
        val requests = listOf(
            Request(user = testUser, image = processingImage),
            Request(user = testUser, image = completedImage)
        )
        every { userRepository.findByUserName("testUser") } returns testUser
        every { requestRepository.findByUser(testUser) } returns requests

        // when
        val result = jobService.getProcessingJobs("testUser")

        // then
        assertEquals(1, result.size)
        assertEquals(JobStatus.PROCESSING, result[0].status)
    }

    @Test
    fun `getProcessingJobs 존재하지 않는 유저면 빈 리스트 반환`() {
        // given
        every { userRepository.findByUserName("unknown") } returns null

        // when
        val result = jobService.getProcessingJobs("unknown")

        // then
        assertEquals(0, result.size)
    }

    @Test
    fun `reExecution PROCESSING 아닌 상태에서 PROCESSING으로 전이 후 이벤트 발행`() {
        // given
        val pendingImage = Image(
            id = "abc123",
            imageUrl = "https://example.com/image.jpg",
            status = JobStatus.PENDING
        )
        every { imageRepository.findById("abc123") } returns Optional.of(pendingImage)
        every { imageRepository.save(any()) } returns pendingImage

        // when
        jobService.reExecution("abc123")

        // then
        assertEquals(JobStatus.PROCESSING, pendingImage.status)
        verify { jobEventPublisher.publishJobProcessStartedEvent(any()) }
    }

    @Test
    fun `reExecution 이미 PROCESSING 상태면 전이 없이 이벤트 발행`() {
        // given
        val processingImage = Image(
            id = "abc123",
            imageUrl = "https://example.com/image.jpg",
            status = JobStatus.PROCESSING
        )
        every { imageRepository.findById("abc123") } returns Optional.of(processingImage)
        every { imageRepository.save(any()) } returns processingImage

        // when
        jobService.reExecution("abc123")

        // then
        assertEquals(JobStatus.PROCESSING, processingImage.status)
        verify { jobEventPublisher.publishJobProcessStartedEvent(any()) }
    }

    @Test
    fun `serverErrorJob 성공 시 SERVER_ERROR로 전이`() {
        // given
        val processingImage = Image(
            id = "abc123",
            imageUrl = "https://example.com/image.jpg",
            status = JobStatus.PROCESSING
        )
        every { imageRepository.findById(any()) } returns Optional.of(processingImage)
        every { imageRepository.save(any()) } returns processingImage
        every { requestRepository.findByImageWithUser(any()) } returns emptyList()

        // when
        jobService.serverErrorJob("abc123", "서버 내부 오류가 발생했습니다")

        // then
        assertEquals(JobStatus.SERVER_ERROR, processingImage.status)
        assertEquals("서버 내부 오류가 발생했습니다", processingImage.errorMessage)
        verify { jobEventPublisher.publishJobCompleted(any()) }
    }

    @Test
    fun `retryJob SERVER_ERROR 상태에서 PENDING으로 전이 후 이벤트 발행`() {
        // given
        val serverErrorImage = Image(
            id = "abc123",
            imageUrl = "https://example.com/image.jpg",
            status = JobStatus.SERVER_ERROR
        )
        every { imageRepository.findById(any()) } returns Optional.of(serverErrorImage)
        every { imageRepository.save(any()) } returns serverErrorImage

        // when
        val result = jobService.retryJob("abc123")

        // then
        assertEquals(JobStatus.PENDING, result.status)
        verify { jobEventPublisher.publishJobCreated(any<JobCreatedEvent>()) }
    }
}