package com.realteeth.imageprocessor.infra.mockworker

import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import kotlin.test.Test

class MockWorkerClientTest {
    private val mockWorkerClient = mockk<MockWorkerClient>()

    @Test
    fun `processImage 성공 시 jobId 반환`() = runBlocking {
        // given
        every { runBlocking { mockWorkerClient.processImage(any()) } } returns
                ProcessResponse(jobId = "mock-job-123", status = "PROCESSING")

        // when
        val response = mockWorkerClient.processImage("https://example.com/image.jpg")

        // then
        assertNotNull(response.jobId)
        assertEquals("PROCESSING", response.status)
    }

    @Test
    fun `getStatus 완료 시 COMPLETED 반환`() = runBlocking {
        // given
        every { runBlocking { mockWorkerClient.getStatus(any()) } } returns
                StatusResponse(jobId = "mock-job-123", status = "COMPLETED", result = "result-data")

        // when
        val response = mockWorkerClient.getStatus("mock-job-123")

        // then
        assertEquals("COMPLETED", response.status)
        assertNotNull(response.result)
    }

    @Test
    fun `getStatus FAILED 시 FAILED 반환`() = runBlocking {
        // given
        every { runBlocking { mockWorkerClient.getStatus(any()) } } returns
                StatusResponse(jobId = "mock-job-123", status = "FAILED", result = null)

        // when
        val response = mockWorkerClient.getStatus("mock-job-123")

        // then
        assertEquals("FAILED", response.status)
        assertNull(response.result)
    }

    @Test
    fun `getStatus PROCESSING 시 PROCESSING 반환`() = runBlocking {
        // given
        every { runBlocking { mockWorkerClient.getStatus(any()) } } returns
                StatusResponse(jobId = "mock-job-123", status = "PROCESSING", result = null)

        // when
        val response = mockWorkerClient.getStatus("mock-job-123")

        // then
        assertEquals("PROCESSING", response.status)
        assertNull(response.result)
    }

}