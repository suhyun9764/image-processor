package com.realteeth.imageprocessor.domain.repository

import com.realteeth.imageprocessor.domain.entity.Image
import com.realteeth.imageprocessor.domain.enums.JobStatus
import org.springframework.data.jpa.repository.JpaRepository

interface ImageRepository : JpaRepository<Image, String> {
    fun findByStatus(status: JobStatus): List<Image>
}