package com.realteeth.imageprocessor.infra.mockworker

import jakarta.annotation.PostConstruct
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientResponseException
import org.springframework.web.reactive.function.client.awaitBody

@Component
class MockWorkerClient(
    @Value("\${mockworker.base-url}") private val baseUrl: String,
    @Value("\${mockworker.candidate-name}") private val candidateName: String,
    @Value("\${mockworker.email}") private val email: String
){
    private val webClient = WebClient.builder()
        .baseUrl(baseUrl)
        .build()

    private var apiKey: String = ""

    @PostConstruct
    fun init() {
        apiKey = issueApiKey()
    }

    private fun issueApiKey(): String {
        return webClient.post()
            .uri("/mock/auth/issue-key")
            .bodyValue(IssueKeyRequest(candidateName, email))
            .retrieve()
            .bodyToMono(IssueKeyResponse::class.java)
            .block()
            ?.apiKey ?: throw IllegalStateException("API Key 발급 실패")
    }

    suspend fun processImage(imageUrl: String): ProcessResponse {
        return executeWithRetry {
            webClient.post()
                .uri("/mock/process")
                .header("X-API-KEY", apiKey)
                .bodyValue(ProcessRequest(imageUrl))
                .retrieve()
                .awaitBody()
        }
    }

    suspend fun getStatus(mockJobId: String): StatusResponse {
        return executeWithRetry {
            webClient.get()
                .uri("/mock/process/$mockJobId")
                .header("X-API-KEY", apiKey)
                .retrieve()
                .awaitBody()
        }
    }

    private suspend fun <T> executeWithRetry(block: suspend () -> T): T {
        return try {
            block()
        } catch (e: WebClientResponseException.Unauthorized) {
            apiKey = issueApiKey()
            block()
        }
    }
}

data class IssueKeyRequest(val candidateName: String, val email: String)
data class IssueKeyResponse(val apiKey: String)
data class ProcessRequest(val imageUrl: String)
data class ProcessResponse(val jobId: String, val status: String)
data class StatusResponse(val jobId: String, val status: String, val result: String?)