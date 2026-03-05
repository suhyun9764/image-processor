package com.realteeth.imageprocessor.domain.entity

import com.realteeth.imageprocessor.domain.enums.JobStatus
import jakarta.persistence.*
import java.time.LocalDateTime

@Entity
@Table(name = "job")
class Job(
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(columnDefinition = "VARCHAR(36)")
    val id: String? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,

    @Column(name = "image_url", nullable = false, columnDefinition = "TEXT")
    val imageUrl: String,

    @Column(name = "image_url_hash", nullable = false, length = 64, unique = true)
    val imageUrlHash: String,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var status: JobStatus = JobStatus.PENDING,

    @Column(name = "created_at", nullable = false)
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "completed_at")
    var completedAt: LocalDateTime? = null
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