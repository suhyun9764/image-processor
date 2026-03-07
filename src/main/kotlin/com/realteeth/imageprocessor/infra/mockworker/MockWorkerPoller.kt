package com.realteeth.imageprocessor.infra.mockworker

import com.realteeth.imageprocessor.domain.event.JobCreatedEvent
import com.realteeth.imageprocessor.domain.event.JobPollingResumedEvent
import com.realteeth.imageprocessor.domain.service.JobService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.event.EventListener
import org.springframework.dao.DataAccessException
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.stereotype.Component

@Component
class MockWorkerPoller(
    private val mockWorkerClient: MockWorkerClient,
    private val jobService: JobService,
    @Value("\${mockworker.poll.max-attempts}") private val maxAttempts: Int,
    @Value("\${mockworker.poll.poll-delay-ms}") private val pollDelayMs: Long,
    @Value("\${mockworker.poll.db-max-retries}") private val dbMaxRetries: Int,
    @Value("\${mockworker.poll.db-retry-delay-ms}") private val dbRetryDelayMs: Long,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {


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
        }.onFailure { e ->
            when (e) {
                is OptimisticLockingFailureException -> { /* 무시 */ }
                else -> jobService.serverErrorJob(jobId, e.message ?: "서버 오류")
            }
        }
    }

    private suspend fun reProcess(imageId: String, mockJobId: String) {
        runCatching {
            jobService.reExecution(imageId)
            println("[reProcess] reExecution 완료: $imageId")
            poll(imageId, mockJobId)
        }.onFailure { e ->
            println("[reProcess] 실패: ${e.message}")
            when (e) {
                is OptimisticLockingFailureException -> { /* 무시 */ }
                else -> jobService.serverErrorJob(imageId, e.message ?: "서버 오류")

            }
        }
    }

    private suspend fun poll(jobId: String, mockJobId: String) {
        repeat(maxAttempts) { attempt ->
            delay(pollDelayMs)
            println("[polling] 시작 : $jobId")
            if (attempt == maxAttempts - 1) {
                jobService.timeoutJob(jobId)
                return
            }

            val finished = runCatching { handlePollResponse(jobId, mockJobId) }
                .onFailure { e ->
                    jobService.serverErrorJob(jobId, e.message ?: "폴링 중 서버 오류")
                    return
                }
                .getOrDefault(false)

            if (finished) return
        }
    }

    private suspend fun handlePollResponse(jobId: String, mockJobId: String): Boolean {
        val statusResponse = mockWorkerClient.getStatus(mockJobId)
        return when (statusResponse.status) {
            "COMPLETED" -> {
                retryDbOperation { jobService.completeJob(jobId, statusResponse.result ?: "") }
                true
            }
            "FAILED" -> {
                retryDbOperation { jobService.failJob(jobId, "Mock Worker 처리 실패") }
                true
            }
            else -> false
        }
    }

    private suspend fun retryDbOperation(
        maxRetries: Int = dbMaxRetries,
        block: suspend () -> Unit
    ) {
        repeat(maxRetries) { attempt ->
            runCatching { block() }
                .onSuccess { return }
                .onFailure { e ->
                    if (e is DataAccessException) {
                        if (attempt == maxRetries - 1) throw e
                        delay(dbRetryDelayMs * (attempt + 1))
                    } else {
                        throw e
                    }
                }
        }
    }
}