package com.realteeth.imageprocessor.domain.repository

import com.realteeth.imageprocessor.domain.entity.Image
import com.realteeth.imageprocessor.domain.entity.User
import com.realteeth.imageprocessor.domain.enums.JobStatus
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository

interface ImageRepository : JpaRepository<Image, String>{
    fun findByImageUrlHash(imageUrlHash : String) : Image?
    fun findByStatus(status: JobStatus): List<Image>
}