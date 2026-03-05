package com.realteeth.imageprocessor.domain.repository

import com.realteeth.imageprocessor.domain.entity.Job
import com.realteeth.imageprocessor.domain.entity.JobExecution
import org.springframework.data.jpa.repository.JpaRepository

interface JobExecutionRepository : JpaRepository<JobExecution, String> {
    fun findByJob(job: Job): List<JobExecution>
    fun findTopByJobOrderByExecutedAtDesc(job: Job): JobExecution?
}