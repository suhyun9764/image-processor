package com.realteeth.imageprocessor.domain

import com.realteeth.imageprocessor.api.dto.request.CreateJobRequest
import com.realteeth.imageprocessor.domain.enums.JobStatus
import com.realteeth.imageprocessor.domain.event.*
import com.realteeth.imageprocessor.domain.repository.ImageRepository
import com.realteeth.imageprocessor.domain.repository.RequestRepository
import com.realteeth.imageprocessor.domain.repository.UserRepository
import com.realteeth.imageprocessor.domain.service.JobService
import com.realteeth.imageprocessor.infra.mockworker.MockWorkerClient
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.mock.mockito.MockBean
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.annotation.Transactional


@SpringBootTest
@ActiveProfiles("test")
@Transactional
class JobServiceIntegrationTest {

    @Autowired
    lateinit var jobService: JobService
    @Autowired
    lateinit var imageRepository: ImageRepository
    @Autowired
    lateinit var userRepository: UserRepository
    @Autowired
    lateinit var requestRepository: RequestRepository
    @Autowired
    lateinit var eventCaptor: TestEventCaptor
    @Autowired
    lateinit var jobEventPublisher: JobEventPublisher

    @MockBean
    lateinit var mockWorkerClient: MockWorkerClient

    @BeforeEach
    fun setUp() {
        eventCaptor.clear()
    }

    @Test
    fun `새 이미지 요청 시 Image와 Request가 저장되고 JobCreatedEvent 발행`() {
        // when
        val result = jobService.createJob(
            CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg")
        )

        // then
        assertNotNull(imageRepository.findById(result.imageId))
        assertEquals(JobStatus.PENDING, result.status)

        val user = userRepository.findByUserName("testUser")
        assertNotNull(user)

        assertEquals(1, requestRepository.findByUser(user!!).size)

        assertEquals(1, eventCaptor.jobCreatedEvents.size)
        assertEquals(result.imageId, eventCaptor.jobCreatedEvents[0].jobId)
    }

    @Test
    fun `같은 이미지 중복 요청 시 Image 재사용`() {
        // given
        val request = CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg")
        jobService.createJob(request)
        eventCaptor.clear()

        val result = jobService.createJob(request)

        // then
        assertEquals(JobStatus.PENDING, result.status)
        assertEquals(1, imageRepository.findAll().size)
        assertEquals(1, eventCaptor.jobCreatedEvents.size)
    }

    @Test
    fun `완료된 이미지 중복 요청 시 이벤트 미발행`() {
        // given
        val request = CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg")
        val result = jobService.createJob(request)
        jobService.startExecution(result.imageId, "mock-job-123")
        jobService.completeJob(result.imageId, "processed-result")
        eventCaptor.clear()

        // when
        jobService.createJob(request)

        // then
        assertEquals(1, imageRepository.findAll().size)
        assertEquals(0, eventCaptor.jobCreatedEvents.size)  // COMPLETED면 이벤트 미발행
    }

    @Test
    fun `같은 이미지를 다른 유저가 요청해도 Image는 하나`() {
        // given
        val imageUrl = "https://example.com/image.jpg"

        // when
        jobService.createJob(CreateJobRequest(userName = "userA", imageUrl = imageUrl))
        jobService.createJob(CreateJobRequest(userName = "userB", imageUrl = imageUrl))

        // then
        assertEquals(1, imageRepository.findAll().size)
        assertEquals(2, userRepository.findAll().size)
        assertEquals(2, requestRepository.findAll().size)
    }

    @Test
    fun `startExecution 시 PROCESSING 전이 및 이벤트 발행`() {
        // given
        val result = jobService.createJob(
            CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg")
        )
        eventCaptor.clear()

        // when
        jobService.startExecution(result.imageId, "mock-job-123")

        // then
        val image = imageRepository.findById(result.imageId).get()
        assertEquals(JobStatus.PROCESSING, image.status)
        assertEquals("mock-job-123", image.mockJobId)

        assertEquals(1, eventCaptor.jobProcessStartedEvents.size)
        assertEquals(result.imageId, eventCaptor.jobProcessStartedEvents[0].jobId)
    }

    @Test
    fun `completeJob 시 COMPLETED 전이 및 이벤트 발행`() {
        // given
        val result = jobService.createJob(
            CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg")
        )
        jobService.startExecution(result.imageId, "mock-job-123")
        eventCaptor.clear()

        // when
        jobService.completeJob(result.imageId, "processed-result")

        // then
        val image = imageRepository.findById(result.imageId).get()
        assertEquals(JobStatus.COMPLETED, image.status)
        assertEquals("processed-result", image.result)
        assertNotNull(image.completedAt)

        assertEquals(1, eventCaptor.jobCompletedEvents.size)
        assertEquals(JobStatus.COMPLETED, eventCaptor.jobCompletedEvents[0].status)
    }

    @Test
    fun `failJob 시 FAILED 전이 및 이벤트 발행`() {
        // given
        val result = jobService.createJob(
            CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg")
        )
        jobService.startExecution(result.imageId, "mock-job-123")
        eventCaptor.clear()

        // when
        jobService.failJob(result.imageId, "처리 실패")

        // then
        val image = imageRepository.findById(result.imageId).get()
        assertEquals(JobStatus.FAILED, image.status)
        assertEquals("처리 실패", image.errorMessage)

        assertEquals(1, eventCaptor.jobCompletedEvents.size)
        assertEquals(JobStatus.FAILED, eventCaptor.jobCompletedEvents[0].status)
    }

    @Test
    fun `timeoutJob 시 TIMEOUT 전이 및 이벤트 발행`() {
        // given
        val result = jobService.createJob(
            CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg")
        )
        jobService.startExecution(result.imageId, "mock-job-123")
        eventCaptor.clear()

        // when
        jobService.timeoutJob(result.imageId)

        // then
        val image = imageRepository.findById(result.imageId).get()
        assertEquals(JobStatus.TIMEOUT, image.status)

        assertEquals(1, eventCaptor.jobCompletedEvents.size)
        assertEquals(JobStatus.TIMEOUT, eventCaptor.jobCompletedEvents[0].status)
    }

    @Test
    fun `retryJob FAILED 상태에서 PENDING 전이 및 JobCreatedEvent 발행`() {
        // given
        val result = jobService.createJob(
            CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg")
        )
        jobService.startExecution(result.imageId, "mock-job-123")
        jobService.failJob(result.imageId, "처리 실패")
        eventCaptor.clear()

        // when
        jobService.retryJob(result.imageId)

        // then
        val image = imageRepository.findById(result.imageId).get()
        assertEquals(JobStatus.PENDING, image.status)
        assertNull(image.errorMessage)

        assertEquals(1, eventCaptor.jobCreatedEvents.size)
    }

    @Test
    fun `retryJob TIMEOUT 상태에서 PENDING 전이 및 JobPollingResumedEvent 발행`() {
        // given
        val result = jobService.createJob(
            CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg")
        )
        jobService.startExecution(result.imageId, "mock-job-123")
        jobService.timeoutJob(result.imageId)
        eventCaptor.clear()

        // when
        jobService.retryJob(result.imageId)

        // then
        val image = imageRepository.findById(result.imageId).get()
        assertEquals(JobStatus.PENDING, image.status)

        assertEquals(1, eventCaptor.jobPollingResumedEvents.size)
        assertEquals("mock-job-123", eventCaptor.jobPollingResumedEvents[0].mockJobId)
    }

    @Test
    fun `getJobs 유저별 작업 목록 조회`() {
        // given
        jobService.createJob(CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image1.jpg"))
        jobService.createJob(CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image2.jpg"))
        jobService.createJob(CreateJobRequest(userName = "otherUser", imageUrl = "https://example.com/image3.jpg"))

        // when
        val results = jobService.getJobs("testUser", org.springframework.data.domain.PageRequest.of(0, 10))

        // then
        assertEquals(2, results.size)
    }

    @Test
    fun `serverErrorJob 시 SERVER_ERROR 전이 및 이벤트 발행`() {
        // given
        val result = jobService.createJob(
            CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg")
        )
        jobService.startExecution(result.imageId, "mock-job-123")
        eventCaptor.clear()

        // when
        jobService.serverErrorJob(result.imageId, "서버 내부 오류가 발생했습니다")

        // then
        val image = imageRepository.findById(result.imageId).get()
        assertEquals(JobStatus.SERVER_ERROR, image.status)
        assertEquals("서버 내부 오류가 발생했습니다", image.errorMessage)
        assertEquals(1, eventCaptor.jobCompletedEvents.size)
        assertEquals(JobStatus.SERVER_ERROR, eventCaptor.jobCompletedEvents[0].status)
    }

    @Test
    fun `retryJob SERVER_ERROR 상태에서 PENDING 전이 및 JobCreatedEvent 발행`() {
        // given
        val result = jobService.createJob(
            CreateJobRequest(userName = "testUser", imageUrl = "https://example.com/image.jpg")
        )
        jobService.startExecution(result.imageId, "mock-job-123")
        jobService.serverErrorJob(result.imageId, "서버 내부 오류가 발생했습니다")
        eventCaptor.clear()

        // when
        jobService.retryJob(result.imageId)

        // then
        val image = imageRepository.findById(result.imageId).get()
        assertEquals(JobStatus.PENDING, image.status)
        assertNull(image.errorMessage)
        assertEquals(1, eventCaptor.jobCreatedEvents.size)
    }
}

@Component
class TestEventCaptor {
    val jobCreatedEvents = mutableListOf<JobCreatedEvent>()
    val jobCompletedEvents = mutableListOf<JobCompletedEvent>()
    val jobProcessStartedEvents = mutableListOf<JobProcessStartedEvent>()
    val jobPollingResumedEvents = mutableListOf<JobPollingResumedEvent>()

    @EventListener
    fun onJobCreated(event: JobCreatedEvent) {
        jobCreatedEvents.add(event)
    }

    @EventListener
    fun onJobCompleted(event: JobCompletedEvent) {
        jobCompletedEvents.add(event)
    }

    @EventListener
    fun onJobProcessStarted(event: JobProcessStartedEvent) {
        jobProcessStartedEvents.add(event)
    }

    @EventListener
    fun onJobPollingResumed(event: JobPollingResumedEvent) {
        jobPollingResumedEvents.add(event)
    }

    fun clear() {
        jobCreatedEvents.clear()
        jobCompletedEvents.clear()
        jobProcessStartedEvents.clear()
        jobPollingResumedEvents.clear()
    }
}
