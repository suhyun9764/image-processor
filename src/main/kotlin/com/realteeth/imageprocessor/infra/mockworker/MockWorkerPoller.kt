package com.realteeth.imageprocessor.infra.mockworker

import com.realteeth.imageprocessor.domain.event.JobCreatedEvent
import com.realteeth.imageprocessor.domain.event.JobPollingResumedEvent
import com.realteeth.imageprocessor.domain.service.JobService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

@Component
class MockWorkerPoller(
    private val mockWorkerClient: MockWorkerClient,
    private val jobService: JobService,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    companion object {
        private const val MAX_ATTEMPTS = 12
        private const val POLL_DELAY_MS = 5000L
    }

    @EventListener
    fun onJobCreated(event: JobCreatedEvent) {
        scope.launch { process(event.jobId, event.imageUrl) }
    }

    @EventListener
    fun onJobPollingResumed(event: JobPollingResumedEvent) {
        scope.launch { reProcess(event.imageId, event.mockJobId) }
    }

    private suspend fun process(jobId: String, imageUrl: String) {
        runCatching {
            val processResponse = mockWorkerClient.processImage(imageUrl)
            jobService.startExecution(jobId, processResponse.jobId)
            poll(jobId, processResponse.jobId)
        }.onFailure {
            jobService.failJob(jobId, it.message ?: "알 수 없는 오류")
        }
    }

    private suspend fun reProcess(imageId: String, mockJobId: String) {
        runCatching {
            jobService.reExecution(imageId)
            poll(imageId, mockJobId)
        }.onFailure {
            jobService.failJob(imageId, it.message ?: "알 수 없는 오류")
        }
    }

    private suspend fun poll(jobId: String, mockJobId: String) {
        repeat(MAX_ATTEMPTS) { attempt ->
            delay(POLL_DELAY_MS)

            if (attempt == MAX_ATTEMPTS - 1) {
                jobService.timeoutJob(jobId)
                return
            }

            val finished = runCatching { handlePollResponse(jobId, mockJobId) }
                .onFailure { jobService.failJob(jobId, it.message ?: "폴링 중 오류 발생") }
                .getOrDefault(false)

            if (finished) return
        }
    }

    private suspend fun handlePollResponse(jobId: String, mockJobId: String): Boolean {
        val statusResponse = mockWorkerClient.getStatus(mockJobId)
        return when (statusResponse.status) {
            "COMPLETED" -> { jobService.completeJob(jobId, statusResponse.result ?: ""); true }
            "FAILED" -> { jobService.failJob(jobId, "Mock Worker 처리 실패"); true }
            else -> false
        }
    }
}