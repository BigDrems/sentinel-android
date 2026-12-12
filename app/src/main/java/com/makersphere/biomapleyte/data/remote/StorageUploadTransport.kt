package com.makersphere.biomapleyte.data.remote

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface StorageUploadResult {
    data object Uploaded : StorageUploadResult
    data class Rejected(val status: Int) : StorageUploadResult
    data class NetworkError(val failure: NetworkFailure) : StorageUploadResult
    data object InvalidUrl : StorageUploadResult
    data object InvalidFile : StorageUploadResult
}

fun interface StorageUploadTransport {
    suspend fun put(uploadUrl: String, file: File, fileType: String): StorageUploadResult
}

/** Streams one photo to the project Storage host without routing binary data through the API. */
class UrlConnectionStorageUploadTransport(
    private val projectUrl: String,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 30_000,
) : StorageUploadTransport {

    override suspend fun put(uploadUrl: String, file: File, fileType: String): StorageUploadResult =
        withContext(io) {
            if (!file.isFile || file.length() !in 1..MAX_FILE_BYTES || fileType !in SUPPORTED_TYPES) {
                return@withContext StorageUploadResult.InvalidFile
            }
            if (!isProjectStorageUrl(uploadUrl, projectUrl)) return@withContext StorageUploadResult.InvalidUrl

            val startedAt = System.nanoTime()
            val connection = try {
                URL(uploadUrl).openConnection() as HttpURLConnection
            } catch (_: IllegalArgumentException) {
                return@withContext StorageUploadResult.InvalidUrl
            } catch (error: IOException) {
                return@withContext StorageUploadResult.NetworkError(
                    classifyNetworkFailure(error, elapsedMs = elapsedMillis(startedAt)),
                )
            }
            try {
                connection.requestMethod = "PUT"
                connection.connectTimeout = connectTimeoutMs
                connection.readTimeout = readTimeoutMs
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", fileType)
                connection.setFixedLengthStreamingMode(file.length())
                file.inputStream().use { input ->
                    connection.outputStream.use { output -> input.copyTo(output, DEFAULT_BUFFER_SIZE) }
                }
                val status = connection.responseCode
                if (status in 200..299) {
                    connection.inputStream?.close()
                    StorageUploadResult.Uploaded
                } else {
                    connection.errorStream?.close()
                    StorageUploadResult.Rejected(status)
                }
            } catch (error: IOException) {
                StorageUploadResult.NetworkError(classifyNetworkFailure(error, elapsedMillis(startedAt)))
            } finally {
                connection.disconnect()
            }
        }

    private fun elapsedMillis(startedAt: Long) = (System.nanoTime() - startedAt) / 1_000_000

    companion object {
        const val MAX_FILE_BYTES = 10L * 1024 * 1024
        val SUPPORTED_TYPES = setOf("image/jpeg", "image/png", "image/webp")

        fun isProjectStorageUrl(uploadUrl: String, projectUrl: String): Boolean = try {
            val target = URI(uploadUrl)
            val project = URI(projectUrl)
            target.scheme == "https" &&
                target.host != null &&
                target.host.equals(project.host, ignoreCase = true) &&
                target.port == project.port &&
                target.rawUserInfo == null &&
                target.rawFragment == null
        } catch (_: Exception) {
            false
        }
    }
}
