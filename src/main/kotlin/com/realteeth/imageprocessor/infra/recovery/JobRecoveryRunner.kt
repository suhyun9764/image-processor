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
            JobStatus.TIMEOUT,
            JobStatus.SERVER_ERROR
        )
    }

    override fun run(args: ApplicationArguments) {
        val images = imageRepository.findByStatusIn(RECOVERABLE_STATUSES)
        if (images.isEmpty()) return

        resetRetryableImages(images)
        images.forEach { recover(it) }
    }

    private fun resetRetryableImages(images: List<Image>) {
        images
            .filter { it.status == JobStatus.TIMEOUT || it.status == JobStatus.SERVER_ERROR }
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