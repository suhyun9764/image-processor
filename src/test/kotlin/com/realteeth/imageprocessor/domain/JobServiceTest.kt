package com.realteeth.imageprocessor.domain

import com.realteeth.imageprocessor.api.dto.request.CreateJobRequest
import com.realteeth.imageprocessor.domain.entity.Job
import com.realteeth.imageprocessor.domain.entity.JobExecution
import com.realteeth.imageprocessor.domain.entity.User
import com.realteeth.imageprocessor.domain.enums.JobStatus
import com.realteeth.imageprocessor.domain.event.JobCreatedEvent
import com.realteeth.imageprocessor.domain.event.JobEventPublisher
import com.realteeth.imageprocessor.domain.repository.JobExecutionRepository
import com.realteeth.imageprocessor.domain.repository.JobRepository
import com.realteeth.imageprocessor.domain.repository.UserRepository
import com.realteeth.imageprocessor.domain.service.JobService
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.assertThrows
import java.util.*
import kotlin.test.Test

class JobServiceTest {

    private val jobRepository = mockk<JobRepository>()
    private val userRepository = mockk<UserRepository>()
    private val jobExecutionRepository = mockk<JobExecutionRepository>()
    private val jobEventPublisher = mockk<JobEventPublisher>(relaxed = true)

    private val jobService = JobService(
        jobRepository = jobRepository,
        userRepository = userRepository,
        jobExecutionRepository = jobExecutionRepository,
        eventPublisher = jobEventPublisher
    )

    private val testUser = User(id = "user-1", userName = "testUser")
    private val testJob = Job(
        id = "job-1",
        user = testUser,
        imageUrl = "https://example.com/image.jpg",
        imageUrlHash = "abc123"
    )

    @Test
    fun `새로운 Job 생성 성공`() {
        // given
        every { userRepository.findByUserName("testUser") } returns testUser
        every { jobRepository.findByImageUrlHash(any()) } returns null
        every { jobRepository.save(any()) } returns testJob

        // when
        val result =
            jobService.createJob(CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg"))

        // then
        assertEquals("job-1", result.jobId)
        assertEquals(JobStatus.PENDING, result.status)
        verify { jobEventPublisher.publishJobCreated(any<JobCreatedEvent>()) }
    }

    @Test
    fun `신규 유저면 유저 생성 후 Job 생성`() {
        // given
        every { userRepository.findByUserName("newUser") } returns null
        every { userRepository.save(any()) } returns testUser
        every { jobRepository.findByImageUrlHash(any()) } returns null
        every { jobRepository.save(any()) } returns testJob

        // when
        val result =
            jobService.createJob(CreateJobRequest(userName = "newUser", imageUrl = "https://example.com/image.jpg"))

        // then
        assertEquals("job-1", result.jobId)
        verify { userRepository.save(any()) }
    }

    @Test
    fun `중복 요청 시 기존 Job 반환`() {
        // given
        every { userRepository.findByUserName("testUser") } returns testUser
        every { jobRepository.findByImageUrlHash(any()) } returns testJob

        // when
        val result =
            jobService.createJob(CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg"))

        // then
        assertEquals("job-1", result.jobId)
        verify(exactly = 0) { jobRepository.save(any()) }
        verify(exactly = 0) { jobEventPublisher.publishJobCreated(any()) }
    }

    @Test
    fun `startExecution 성공 시 PROCESSING으로 전이`() {
        // given
        every { jobRepository.findById("job-1") } returns Optional.of(testJob)
        every { jobRepository.save(any()) } returns testJob
        every { jobExecutionRepository.save(any()) } returns mockk()

        // when
        jobService.startExecution("job-1", "mock-job-1")

        // then
        assertEquals(JobStatus.PROCESSING, testJob.status)
        verify { jobExecutionRepository.save(any()) }
    }

    @Test
    fun `허용되지 않는 상태 전이 시 예외 발생`() {
        // given
        val completedJob = Job(
            id = "job-1",
            user = testUser,
            imageUrl = "https://example.com/image.jpg",
            imageUrlHash = "abc123",
            status = JobStatus.COMPLETED
        )
        every { jobRepository.findById("job-1") } returns Optional.of(completedJob)

        // then
        assertThrows<IllegalStateException> {
            jobService.startExecution("job-1", "mock-job-1")
        }
    }

    @Test
    fun `completeJob 성공 시 COMPLETED로 전이`() {
        // given
        val processingJob = Job(
            id = "job-1",
            user = testUser,
            imageUrl = "https://example.com/image.jpg",
            imageUrlHash = "abc123",
            status = JobStatus.PROCESSING
        )
        val execution = JobExecution(job = processingJob, mockJobId = "mock-job-1")

        every { jobRepository.findById("job-1") } returns Optional.of(processingJob)
        every { jobRepository.save(any()) } returns processingJob
        every { jobExecutionRepository.findTopByJobOrderByExecutedAtDesc(any()) } returns execution
        every { jobExecutionRepository.save(any()) } returns execution

        // when
        jobService.completeJob("job-1", "result-data")

        // then
        assertEquals(JobStatus.COMPLETED, processingJob.status)
        assertEquals("result-data", execution.result)
    }

    @Test
    fun `failJob 성공 시 FAILED로 전이`() {
        // given
        val processingJob = Job(
            id = "job-1",
            user = testUser,
            imageUrl = "https://example.com/image.jpg",
            imageUrlHash = "abc123",
            status = JobStatus.PROCESSING
        )
        val execution = JobExecution(job = processingJob, mockJobId = "mock-job-1")

        every { jobRepository.findById("job-1") } returns Optional.of(processingJob)
        every { jobRepository.save(any()) } returns processingJob
        every { jobExecutionRepository.findTopByJobOrderByExecutedAtDesc(any()) } returns execution
        every { jobExecutionRepository.save(any()) } returns execution

        // when
        jobService.failJob("job-1", "오류 발생")

        // then
        assertEquals(JobStatus.FAILED, processingJob.status)
        assertEquals("오류 발생", execution.errorMessage)
    }
}