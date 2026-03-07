package com.realteeth.imageprocessor.infra.mockworker

import com.realteeth.imageprocessor.domain.event.JobCreatedEvent
import com.realteeth.imageprocessor.domain.service.JobService
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class MockWorkerPollerTest {
    private val mockWorkerClient = mockk<MockWorkerClient>()
    private val jobService = mockk<JobService>(relaxed = true)


    private fun createPoller(scope: CoroutineScope) = MockWorkerPoller(
        mockWorkerClient = mockWorkerClient,
        jobService = jobService,
        maxAttempts = 3,
        pollDelayMs = 1000L,
        dbMaxRetries = 3,
        dbRetryDelayMs = 1000L,
        scope = scope
    )

    @Test
    fun `COMPLETED 응답 시 completeJob 호출`() = runTest {
        val poller = createPoller(this)

        coEvery { mockWorkerClient.processImage(any()) } returns
                ProcessResponse(jobId = "mock-job-1", status = "PROCESSING")
        coEvery { mockWorkerClient.getStatus("mock-job-1") } returns
                StatusResponse(jobId = "mock-job-1", status = "COMPLETED", result = "result-data")

        poller.onJobCreated(JobCreatedEvent(jobId = "job-1", imageUrl = "https://example.com/image.jpg"))
        advanceUntilIdle()

        coVerify { jobService.startExecution("job-1", "mock-job-1") }
        coVerify { jobService.completeJob("job-1", "result-data") }
    }

    @Test
    fun `FAILED 응답 시 failJob 호출`() = runTest {
        val poller = createPoller(this)

        coEvery { mockWorkerClient.processImage(any()) } returns
                ProcessResponse(jobId = "mock-job-1", status = "PROCESSING")
        coEvery { mockWorkerClient.getStatus("mock-job-1") } returns
                StatusResponse(jobId = "mock-job-1", status = "FAILED", result = null)

        poller.onJobCreated(JobCreatedEvent(jobId = "job-1", imageUrl = "https://example.com/image.jpg"))
        advanceUntilIdle()

        coVerify { jobService.failJob("job-1", "Mock Worker 처리 실패") }
    }
}