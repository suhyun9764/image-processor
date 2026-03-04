package com.realteeth.imageprocessor.domain.enums

enum class JobStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED;

    fun canTransitionTo(next : JobStatus) : Boolean{
        return when (this){
            PENDING -> next == PROCESSING
            PROCESSING -> next == COMPLETED || next == FAILED
            COMPLETED -> false
            FAILED -> false
        }
    }
}