package com.realteeth.imageprocessor.infra.recovery

import com.realteeth.imageprocessor.domain.entity.Image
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

    companion object {
        private val RECOVERABLE_STATUSES = listOf(
            JobStatus.PROCESSING,
            JobStatus.PENDING,
            JobStatus.TIMEOUT
        )
    }

    override fun run(args: ApplicationArguments) {
        val images = imageRepository.findByStatusIn(RECOVERABLE_STATUSES)
        if (images.isEmpty()) return

        resetTimeoutImages(images)
        images.forEach { recover(it) }
    }

    private fun resetTimeoutImages(images: List<Image>) {
        images
            .filter { it.status == JobStatus.TIMEOUT }
            .forEach { image ->
                image.transitionTo(JobStatus.PENDING)
                imageRepository.save(image)
            }
    }

    private fun recover(image: Image) {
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