package com.realteeth.imageprocessor.domain

import com.realteeth.imageprocessor.domain.api.dto.request.CreateJobRequest
import com.realteeth.imageprocessor.domain.entity.Job
import com.realteeth.imageprocessor.domain.entity.User
import com.realteeth.imageprocessor.domain.enums.JobStatus
import com.realteeth.imageprocessor.domain.repository.JobRepository
import com.realteeth.imageprocessor.domain.repository.UserRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.springframework.context.ApplicationEventPublisher
import kotlin.test.Test

class JobServiceTest {
    private val jobRepository = mockk<JobRepository>()
    private val userRepository = mockk<UserRepository>()
    private val eventPublisher = mockk<ApplicationEventPublisher>(relaxed = true)

    private val jobService = JobService(
        jobRepository = jobRepository,
        userRepository = userRepository,
        eventPublisher = eventPublisher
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
        val result = jobService.createJob(CreateJobRequest(
            userName = "testUser",
            imageUrl = "https://example.com/image.jpg"
        ))

        // then
        assertEquals("job-1", result.jobId)
        assertEquals(JobStatus.PENDING, result.status)
        verify { eventPublisher.publishEvent(any<JobCreatedEvent>()) }
    }

    @Test
    fun `중복 요청 시 기존 Job 반환`() {
        // given
        every { userRepository.findByUserName("testUser") } returns testUser
        every { jobRepository.findByImageUrlHash(any()) } returns testJob

        // when
        val result = jobService.createJob(CreateJobRequest(
            userName = "testUser",
            imageUrl = "https://example.com/image.jpg"
        ))

        // then
        assertEquals("job-1", result.jobId)
        verify(exactly = 0) { jobRepository.save(any()) }
        verify(exactly = 0) { eventPublisher.publishEvent(any()) }
    }
}