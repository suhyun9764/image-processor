package com.realteeth.imageprocessor.infra.recovery

import com.realteeth.imageprocessor.domain.enums.JobStatus
import com.realteeth.imageprocessor.domain.event.JobCreatedEvent
import com.realteeth.imageprocessor.domain.event.JobEventPublisher
import com.realteeth.imageprocessor.domain.event.JobPollingResumedEvent
import com.realteeth.imageprocessor.domain.repository.ImageRepository
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.stereotype.Component

@Component
class JobRecoveryRunner(
    private val imageRepository: ImageRepository,
    private val jobEventPublisher: JobEventPublisher
) : ApplicationRunner {

    override fun run(args: ApplicationArguments) {
        val processingImages = imageRepository.findByStatus(JobStatus.PROCESSING)
        val pendingImages = imageRepository.findByStatus(JobStatus.PENDING)
        val timeoutImages = imageRepository.findByStatus(JobStatus.TIMEOUT)

        if (processingImages.isEmpty() && pendingImages.isEmpty() && timeoutImages.isEmpty()) return

        timeoutImages.forEach { image ->
            image.transitionTo(JobStatus.PENDING)
            imageRepository.save(image)
        }

        (processingImages + pendingImages + timeoutImages).forEach { image ->
            println("[Recovery] ${image.id} 복구")
            if (image.mockJobId != null) {
                jobEventPublisher.publishJobPollingResumed(
                    JobPollingResumedEvent(image.id, image.mockJobId!!)
                )
            } else {
                jobEventPublisher.publishJobCreated(
                    JobCreatedEvent(image.id, image.imageUrl)
                )
            }
        }
    }
}