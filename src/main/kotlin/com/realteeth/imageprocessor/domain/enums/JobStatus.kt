package com.realteeth.imageprocessor.domain.enums

enum class JobStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED,
    SERVER_ERROR,
    TIMEOUT;

    fun canTransitionTo(next : JobStatus) : Boolean{
        return when (this){
            PENDING -> next == PROCESSING
            PROCESSING -> next == COMPLETED || next == FAILED || next == TIMEOUT || next == SERVER_ERROR
            COMPLETED -> false
            FAILED -> next == PROCESSING
            SERVER_ERROR -> next == PENDING
            TIMEOUT -> next == PROCESSING || next == PENDING
        }
    }
}