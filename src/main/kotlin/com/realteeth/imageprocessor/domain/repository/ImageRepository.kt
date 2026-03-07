package com.realteeth.imageprocessor.domain.repository

import com.realteeth.imageprocessor.domain.entity.Image
import com.realteeth.imageprocessor.domain.entity.User
import com.realteeth.imageprocessor.domain.enums.JobStatus
import org.springframework.data.domain.Page
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.domain.Pageable

interface ImageRepository : JpaRepository<Image, String> {
    fun findByStatus(status: JobStatus): List<Image>
    @Query("""
    SELECT DISTINCT i FROM Image i 
    JOIN Request r ON r.image = i 
    WHERE r.user = :user 
    ORDER BY i.createdAt DESC
""")
    fun findByUser(user: User, pageable: Pageable): Page<Image>
    fun findByStatusIn(statuses: List<JobStatus>): List<Image>
}