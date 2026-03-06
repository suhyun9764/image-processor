package com.realteeth.imageprocessor.api.sse

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

interface SseSessionStore {
    fun register(username: String): SseEmitter
    fun unregister(username: String)
    fun send(username: String, eventName: String, data: Any)
}