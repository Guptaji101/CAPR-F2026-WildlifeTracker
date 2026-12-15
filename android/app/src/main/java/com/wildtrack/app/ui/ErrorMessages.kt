package com.wildtrack.app.ui

import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException

/** A short message for the user about why loading failed. */
fun Throwable.toUserMessage(notFound: String = "Nothing was found."): String = when (this) {
    is HttpException -> when (code()) {
        404 -> notFound
        400 -> "The request wasn't accepted (HTTP 400)."
        else -> "The WildTrack server or GBIF had a problem (HTTP ${code()}). Please try again."
    }
    is IOException -> "Couldn't reach WildTrack. Check your internet connection and try again."
    is SerializationException -> "The server sent an answer the app couldn't read."
    else -> message ?: "Something went wrong."
}
