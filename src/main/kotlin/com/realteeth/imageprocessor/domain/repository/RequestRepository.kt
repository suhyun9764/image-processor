package com.realteeth.imageprocessor.domain.repository

import com.realteeth.imageprocessor.domain.entity.Image
import com.realteeth.imageprocessor.domain.entity.Request
import com.realteeth.imageprocessor.domain.entity.User
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository

interface RequestRepository : JpaRepository<Request, String> {
    fun findByUser(user: User, pageable: Pageable): Page<Request>
    fun findByUser(user: User): List<Request>
    fun findByUserAndImage(user: User, image: Image): Request?
    fun findByImage(image: Image): List<Request>

}