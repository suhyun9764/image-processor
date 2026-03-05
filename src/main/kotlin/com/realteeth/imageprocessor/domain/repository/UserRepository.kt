package com.realteeth.imageprocessor.domain.repository

import com.realteeth.imageprocessor.domain.entity.User
import org.springframework.data.jpa.repository.JpaRepository

interface UserRepository : JpaRepository<User, String> {
    fun findByUserName(username: String): User?
}