package com.realteeth.imageprocessor.api.sse

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

@Component
class InMemorySseSessionStore(@Value("\${sse.timeout-ms}") private val timeoutMs: Long) : SseSessionStore {

    private val emitters = ConcurrentHashMap<String, CopyOnWriteArrayList<SseEmitter>>()
    override fun register(username: String): SseEmitter {
        val emitter = SseEmitter(timeoutMs)

        emitter.onCompletion { emitters[username]?.remove(emitter) }
        emitter.onTimeout { emitters[username]?.remove(emitter) }
        emitter.onError { emitters[username]?.remove(emitter) }

        emitters.getOrPut(username) { CopyOnWriteArrayList() }.add(emitter)
        return emitter
    }

    override fun unregister(username: String) {
        val list = emitters.remove(username)
        list?.forEach { try { it.complete() } catch (e: Exception) {} }
    }

    override fun send(username: String, eventName: String, data: Any) {
        emitters[username]?.forEach { emitter ->
            try {
                emitter.send(
                    SseEmitter.event()
                        .name(eventName)
                        .data(data)
                )
            } catch (e: Exception) {
                emitters[username]?.remove(emitter)
            }
        }
    }
}