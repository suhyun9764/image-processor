package com.realteeth.imageprocessor.domain.repository

import com.realteeth.imageprocessor.domain.entity.Job
import com.realteeth.imageprocessor.domain.entity.User
import com.realteeth.imageprocessor.domain.enums.JobStatus
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository

interface JobRepository : JpaRepository<Job, String>{
    fun findByImageUrlHash(imageUrlHash : String) : Job?
    fun findByUser(user : User, pageable: Pageable): Page<Job>
    fun findByStatus(status: JobStatus): List<Job>
}