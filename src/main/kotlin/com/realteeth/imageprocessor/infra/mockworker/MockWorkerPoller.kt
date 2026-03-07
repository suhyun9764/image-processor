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
    @EventListener
    fun onJobCreated(event: JobCreatedEvent) {
        scope.launch {
            process(event.jobId, event.imageUrl)
        }
    }

    @EventListener
    fun onJobPollingResumed(event: JobPollingResumedEvent) {
        scope.launch {
            reProcess(event.imageId, event.mockJobId)
        }
    }

    private suspend fun process(jobId: String, imageUrl: String) {
        try {
            val processResponse = mockWorkerClient.processImage(imageUrl)

            jobService.startExecution(jobId, processResponse.jobId)

            poll(jobId, processResponse.jobId)

        } catch (e: Exception) {
            jobService.failJob(jobId, e.message ?: "알 수 없는 오류")
        }
    }

    private suspend fun reProcess(imageId: String, mockJobId: String) {
        try {
            jobService.reExecution(imageId)

            poll(imageId, mockJobId)

        } catch (e: Exception) {
            jobService.failJob(imageId, e.message ?: "알 수 없는 오류")
        }
    }

    private suspend fun poll(jobId: String, mockJobId: String) {
        val maxAttempts = 12
        var attempts = 0
        while (true) {
            delay(5000)
            attempts++

            if (attempts >= maxAttempts) {
                jobService.timeoutJob(jobId)
                break
            }

            try {
                println("${mockJobId} 폴링중")
                val statusResponse = mockWorkerClient.getStatus(mockJobId)

                when (statusResponse.status) {
                    "COMPLETED" -> {
                        jobService.completeJob(jobId, statusResponse.result ?: "")
                        break
                    }

                    "FAILED" -> {
                        jobService.failJob(jobId, "Mock Worker 처리 실패")
                        break
                    }
                }
            } catch (e: Exception) {
                jobService.failJob(jobId, e.message ?: "폴링 중 오류 발생")
                break
            }
        }
    }
}