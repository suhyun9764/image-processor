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
        val request = Request(user = testUser, image = testImage)
        val page = PageImpl(listOf(request))

        every { userRepository.findByUserName("testUser") } returns testUser
        every { requestRepository.findByUser(testUser, any()) } returns page

        // when
        val result = jobService.getJobs("testUser", PageRequest.of(0, 10))

        // then
        assertEquals(1, result.size)
        assertEquals("abc123", result[0].imageId)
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
}