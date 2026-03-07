package com.realteeth.imageprocessor.domain.enums

enum class JobStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED,
    TIMEOUT;

    fun canTransitionTo(next : JobStatus) : Boolean{
        return when (this){
            PENDING -> next == PROCESSING
            PROCESSING -> next == COMPLETED || next == FAILED || next == TIMEOUT
            COMPLETED -> false
            FAILED -> next == PROCESSING
            TIMEOUT -> next == PROCESSING || next == PENDING
        }
    }
}