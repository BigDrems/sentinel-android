package com.makersphere.biomapleyte.data.remote

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * One HTTP request. [toString] shows only the method and the path: headers carry tokens and
 * keys, and bodies carry ID tokens and names, so neither may ever reach a log.
 */
class HttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
) {
    override fun toString() = "HttpRequest($method ${url.substringBefore('?').substringAfter("://").substringAfter('/', "")})"
}

/** The status code and the body text (also for 4xx/5xx; it may be empty or not JSON). */
class HttpResponse(val status: Int, val body: String) {
    override fun toString() = "HttpResponse($status)" // bodies can hold tokens
}

/**
 * Why a request got no answer at all. Only [NoNetwork] may be shown as "No connection".
 *
 * Found on the SM-A176B (A1 hand checks, 2026-12-10): with Wi-Fi working, the phone's DNS
 * lookups for the API host sometimes timed out after about 6 s (`NetdEventListenerService:
 * … 255(TIMEOUT), isBlocked=false, 6011ms`). That ends in an UnknownHostException, which the app
 * used to call "No connection". A lookup with no network fails at once; one that times out takes
 * seconds. So the time it took tells the two apart, without the ACCESS_NETWORK_STATE permission.
 */
enum class NetworkFailure {
    /** No network at all: airplane mode, Wi-Fi and data off. */
    NoNetwork,

    /** The network is up, but the server's name couldn't be looked up in time (slow or failing DNS). */
    DnsFailed,

    /** Connected (or connecting) but the server didn't answer in time. */
    TimedOut,

    /**
     * An open connection broke (reset, aborted, closed mid-answer). Android destroys an app's
     * sockets when it goes to the background, so a kept-alive connection can be dead when reused.
     */
    ConnectionLost,

    /** Anything else (TLS failure, refused connection…). */
    Other,
}

/** An [IOException] already sorted into a [NetworkFailure] by the transport. */
class NetworkFailureException(val failure: NetworkFailure, cause: Throwable? = null) :
    IOException("Network failure: $failure", cause)

/** A DNS failure faster than this is "no network"; slower means the network is up but DNS is slow. */
const val FAST_DNS_FAILURE_MS = 1_500L

private val CONNECTION_LOST_MESSAGES = listOf(
    "connection reset", "broken pipe", "software caused connection abort",
    "econnaborted", "econnreset", "epipe", "unexpected end of stream", "connection closed",
)
private val NO_NETWORK_MESSAGES = listOf("enetunreach", "network is unreachable")

/**
 * Sorts an [IOException] from HttpURLConnection. [elapsedMs]: how long the request took before
 * it failed. Looks through the whole cause chain, because TLS wraps socket errors in SSLException.
 */
fun classifyNetworkFailure(error: IOException, elapsedMs: Long): NetworkFailure {
    if (error is NetworkFailureException) return error.failure
    val chain = generateSequence<Throwable>(error) { it.cause }.take(8).toList()
    val messages = chain.mapNotNull { it.message?.lowercase() }
    return when {
        chain.any { it is UnknownHostException } ->
            if (elapsedMs < FAST_DNS_FAILURE_MS) NetworkFailure.NoNetwork else NetworkFailure.DnsFailed
        chain.any { it is NoRouteToHostException } || messages.any { m -> NO_NETWORK_MESSAGES.any(m::contains) } ->
            NetworkFailure.NoNetwork
        chain.any { it is SocketTimeoutException } -> NetworkFailure.TimedOut
        chain.any { it is EOFException } || messages.any { m -> CONNECTION_LOST_MESSAGES.any(m::contains) } ->
            NetworkFailure.ConnectionLost
        else -> NetworkFailure.Other
    }
}

/**
 * Sends one request. Throws an [IOException] (from the real transport always a
 * [NetworkFailureException]) when there is no answer at all, so the app can say why without the
 * ACCESS_NETWORK_STATE permission. Blocking: call it from Dispatchers.IO.
 * Tests replace it with a fake, so no test touches the network.
 */
fun interface HttpTransport {
    @Throws(IOException::class)
    fun execute(request: HttpRequest): HttpResponse
}

/**
 * The real transport, on Android's own HttpURLConnection (no extra library, nothing for R8 to
 * break). HTTPS only; no redirects followed (a redirect would send the Authorization header to a
 * place nobody configured); nothing is logged.
 *
 * Timeouts: Vercel stops the API after 10 s, so 15 s of reading is enough for a slow cold start,
 * and a dead network shows a message in about 25 s at most instead of hanging.
 */
class UrlConnectionTransport(
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 15_000,
) : HttpTransport {

    override fun execute(request: HttpRequest): HttpResponse {
        if (!request.url.startsWith("https://")) throw NetworkFailureException(NetworkFailure.Other)
        val started = System.nanoTime()
        try {
            return send(request)
        } catch (e: IOException) {
            // Sorted here, where the time it took is known (see NetworkFailure). Not logged:
            // messages can contain the host name and nothing here is needed in logcat.
            throw NetworkFailureException(classifyNetworkFailure(e, (System.nanoTime() - started) / 1_000_000), e)
        }
    }

    private fun send(request: HttpRequest): HttpResponse {
        val connection = URL(request.url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = request.method
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            request.headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (request.body != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(request.body.toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            return HttpResponse(status, stream?.use(::readCapped).orEmpty())
        } finally {
            connection.disconnect()
        }
    }

    /** Reads at most [MAX_BODY_BYTES]; our answers are a few hundred bytes, anything bigger is not ours. */
    private fun readCapped(stream: InputStream): String {
        val bytes = stream.readNBytesCompat(MAX_BODY_BYTES)
        return String(bytes, Charsets.UTF_8)
    }

    private fun InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        while (out.size() < limit) {
            val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private companion object {
        const val MAX_BODY_BYTES = 1_000_000
    }
}

/** How long to wait before retrying a GET whose DNS lookup was slow ([NetworkFailure.DnsFailed]). */
const val DNS_RETRY_DELAY_MS = 2_000L

/**
 * Retries a **GET** once, in two cases only:
 * - [NetworkFailure.ConnectionLost]: a kept-alive connection that Android killed while the app was
 *   in the background. Retried at once.
 * - [NetworkFailure.DnsFailed]: the network is up but the host lookup timed out (seen on the
 *   SM-A176B, A1 record §7.1; the retry worked there). Retried after [DNS_RETRY_DELAY_MS].
 * A GET changes nothing on the server, so sending it twice is safe. Never retried: a POST
 * (`POST /v1/me/consent`, Supabase sign-in and refresh), a timeout, or no network.
 *
 * @param pause waits on the calling (IO) thread; tests pass a recorder instead of sleeping.
 */
class RetryGetOnceTransport(
    private val inner: HttpTransport,
    private val pause: (Long) -> Unit = Thread::sleep,
) : HttpTransport {
    override fun execute(request: HttpRequest): HttpResponse = try {
        inner.execute(request)
    } catch (e: NetworkFailureException) {
        if (request.method != "GET") throw e
        when (e.failure) {
            NetworkFailure.ConnectionLost -> inner.execute(request)
            NetworkFailure.DnsFailed -> {
                pause(DNS_RETRY_DELAY_MS)
                inner.execute(request)
            }
            else -> throw e
        }
    }
}
