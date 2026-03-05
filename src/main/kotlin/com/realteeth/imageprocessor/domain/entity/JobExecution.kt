package com.realteeth.imageprocessor.domain.entity

import jakarta.persistence.*
import java.time.LocalDateTime

@Entity
@Table(name = "job_execution")
class JobExecution(
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(columnDefinition = "VARCHAR(36)")
    val id: String? = null,


    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_id", nullable = false)
    val job: Job,

    @Column(name = "mock_job_id")
    var mockJobId: String? = null,

    @Column(columnDefinition = "TEXT")
    var result: String? = null,

    @Column(name = "error_message", length = 500)
    var errorMessage: String? = null,

    @Column(name = "executed_at", nullable = false)
    val executedAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now()
)