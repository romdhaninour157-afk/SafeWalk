package com.safewalk.app.utils

/** One-shot event wrapper for LiveData (avoids re-showing an error or re-navigating after rotation). */
open class Event<out T>(private val content: T) {
    private var handled = false

    fun getContentIfNotHandled(): T? {
        return if (handled) {
            null
        } else {
            handled = true
            content
        }
    }
}