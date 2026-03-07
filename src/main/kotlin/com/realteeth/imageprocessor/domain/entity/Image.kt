package com.realteeth.imageprocessor.domain.entity

import com.realteeth.imageprocessor.domain.enums.JobStatus
import jakarta.persistence.*
import org.hibernate.annotations.DynamicUpdate
import java.time.LocalDateTime

@Entity
@Table(name = "image", indexes = [Index(name = "idx_image_status", columnList = "status")])
@DynamicUpdate
class Image(
    @Id
    @Column(name = "image_url_hash", length = 64)
    val id: String,

    @Column(name = "image_url", nullable = false, columnDefinition = "TEXT")
    val imageUrl: String,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var status: JobStatus = JobStatus.PENDING,

    @Column(columnDefinition = "TEXT")
    var result: String? = null,

    @Column(name = "error_message", length = 500)
    var errorMessage: String? = null,

    @Column(name = "created_at", nullable = false)
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "completed_at")
    var completedAt: LocalDateTime? = null,

    @Column(name = "mock_job_id")
    var mockJobId: String? = null,
) {
    fun transitionTo(next: JobStatus) {
        if (!status.canTransitionTo(next)) {
            throw IllegalStateException("${status}에서 ${next}로 전이할 수 없습니다")
        }
        status = next
        updatedAt = LocalDateTime.now()
        if (next == JobStatus.COMPLETED || next == JobStatus.FAILED) {
            completedAt = LocalDateTime.now()
        }
    }
}