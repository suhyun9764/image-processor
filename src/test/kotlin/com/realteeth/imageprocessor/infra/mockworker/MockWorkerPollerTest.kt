package com.realteeth.imageprocessor.infra.mockworker

import com.realteeth.imageprocessor.domain.event.JobCreatedEvent
import com.realteeth.imageprocessor.domain.service.JobService
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class MockWorkerPollerTest {
    private val mockWorkerClient = mockk<MockWorkerClient>()
    private val jobService = mockk<JobService>(relaxed = true)


    @Test
    fun `COMPLETED 응답 시 completeJob 호출`() = runTest {
        // given
        val poller = MockWorkerPoller(
            mockWorkerClient = mockWorkerClient,
            jobService = jobService,
            scope = this
        )

        coEvery { mockWorkerClient.processImage(any()) } returns
                ProcessResponse(jobId = "mock-job-1", status = "PROCESSING")

        coEvery { mockWorkerClient.getStatus("mock-job-1") } returns
                StatusResponse(jobId = "mock-job-1", status = "COMPLETED", result = "result-data")

        // when
        poller.onJobCreated(JobCreatedEvent(jobId = "job-1", imageUrl = "https://example.com/image.jpg"))
        delay(6000)

        // then
        coVerify { jobService.startExecution("job-1", "mock-job-1") }
        coVerify { jobService.completeJob("job-1", "result-data") }
    }

    @Test
    fun `FAILED 응답 시 failJob 호출`() = runTest {
        // given
        coEvery { mockWorkerClient.processImage(any()) } returns
                ProcessResponse(jobId = "mock-job-1", status = "PROCESSING")
        val poller = MockWorkerPoller(
            mockWorkerClient = mockWorkerClient,
            jobService = jobService,
            scope = this
        )


        coEvery { mockWorkerClient.getStatus("mock-job-1") } returns
                StatusResponse(jobId = "mock-job-1", status = "FAILED", result = null)

        // when
        poller.onJobCreated(JobCreatedEvent(jobId = "job-1", imageUrl = "https://example.com/image.jpg"))
        delay(6000)

        // then
        coVerify { jobService.failJob("job-1", "Mock Worker 처리 실패") }
    }

    @Test
    fun `Mock Worker 호출 실패 시 serverErrorJob 호출`() = runTest {
        // given
        val poller = MockWorkerPoller(
            mockWorkerClient = mockWorkerClient,
            jobService = jobService,
            scope = this
        )

        coEvery { mockWorkerClient.processImage(any()) } throws
                RuntimeException("Mock Worker 연결 실패")

        // when
        poller.onJobCreated(JobCreatedEvent(jobId = "job-1", imageUrl = "https://example.com/image.jpg"))
        advanceUntilIdle()

        // then
        coVerify { jobService.serverErrorJob(eq("job-1"), any()) }
    }
}