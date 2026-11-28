package com.example.sportprog3.data.remote

import com.example.sportprog3.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class AiProviderException(message: String) : Exception(message)

object NvidiaAiClient {
    private const val ENDPOINT = "https://integrate.api.nvidia.com/v1/chat/completions"
    private const val MAX_ATTEMPTS = 3

    val model: String get() = BuildConfig.NVIDIA_MODEL.ifBlank { "nvidia/nemotron-3.5-lightning-30b-a3b" }
    val isConfigured: Boolean get() = BuildConfig.NVIDIA_API_KEY.isNotBlank()

    suspend fun complete(system: String, user: String): String = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            throw AiProviderException(
                "Falta NVIDIA_API_KEY en nvidia.properties. Agrega la clave y recompila la app."
            )
        }
        val body = JSONObject()
            .put("model", model)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", user)))
            .put("temperature", 0.2)
            .put("top_p", 0.7)
            .put("max_tokens", 900)
            .put("chat_template_kwargs", JSONObject().put("enable_thinking", false))
            .put("stream", false)
            .toString()
        var lastError: Exception? = null
        repeat(MAX_ATTEMPTS) { attempt ->
            try {
                return@withContext post(body)
            } catch (e: RetryableAiException) {
                lastError = e
            } catch (e: SocketTimeoutException) {
                lastError = AiProviderException("La IA no respondió a tiempo.")
            } catch (e: IOException) {
                lastError = AiProviderException("Sin conexión con NVIDIA: ${e.message}")
            }
            if (attempt < MAX_ATTEMPTS - 1) delay(1_500L * (attempt + 1))
        }
        throw AiProviderException(lastError?.message ?: "No se pudo generar el resumen.")
    }

    private class RetryableAiException(message: String) : IOException(message)

    private fun post(body: String): String {
        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer ${BuildConfig.NVIDIA_API_KEY}")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            when {
                code == 401 || code == 403 ->
                    throw AiProviderException("NVIDIA rechazó la clave (HTTP $code). Revisa NVIDIA_API_KEY.")
                code == 404 || code == 410 ->
                    throw AiProviderException("El modelo $model ya no está disponible en NVIDIA (HTTP $code). Cambia NVIDIA_MODEL.")
                code == 429 || code >= 500 -> throw RetryableAiException("NVIDIA no disponible (HTTP $code).")
                code !in 200..299 -> throw AiProviderException("Error NVIDIA HTTP $code: ${text.take(200)}")
            }
            val content = JSONObject(text).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").optString("content").trim()
            if (content.isBlank()) throw AiProviderException("La IA devolvió una respuesta vacía.")
            return content
        } finally {
            connection.disconnect()
        }
    }
}
