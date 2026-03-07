package com.realteeth.imageprocessor.domain.entity

import jakarta.persistence.*
import java.time.LocalDateTime

@Entity
@Table(name = "request", uniqueConstraints = [UniqueConstraint(columnNames = ["user_id", "image_url_hash"])])
class Request(
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(columnDefinition = "VARCHAR(36)")
    val id: String? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "image_id", nullable = false)
    val image: Image,

    @Column(name = "created_at", nullable = false)
    val createdAt: LocalDateTime = LocalDateTime.now()
)