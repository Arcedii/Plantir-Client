package com.palantir.client

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class ArtworkLoader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    private val _bitmap = MutableStateFlow<Bitmap?>(null)
    val bitmap: StateFlow<Bitmap?> = _bitmap.asStateFlow()

    private var lastKey = ""

    suspend fun sync(endpoint: String, artId: String) {
        val key = "$endpoint|$artId"
        if (artId.isBlank() || endpoint.isBlank()) {
            lastKey = ""
            _bitmap.value = null
            return
        }
        if (key == lastKey && _bitmap.value != null) return
        lastKey = key
        val loaded = withContext(Dispatchers.IO) { download(endpoint, artId) }
        if (lastKey == key) {
            _bitmap.value = loaded
        }
    }

    private fun download(endpoint: String, artId: String): Bitmap? {
        return try {
            val request = Request.Builder()
                .url("http://$endpoint/artwork?v=$artId")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val bytes = response.body?.bytes() ?: return null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        } catch (_: Exception) {
            null
        }
    }
}
