package com.makersphere.biomapleyte.data.remote

import java.io.IOException

/**
 * Answers HTTP requests from a script, so no test touches the network. Requests are matched by
 * method and path (with query), e.g. `"POST /auth/v1/token?grant_type=refresh_token"`. Each route
 * answers its queued responses in order and then keeps repeating the last one.
 * Thread-safe, for the tests that call it from several coroutines at once.
 */
class FakeTransport(private val delayMs: Long = 0) : HttpTransport {
    private val lock = Any()
    private val _requests = mutableListOf<HttpRequest>()
    private val routes = mutableMapOf<String, ArrayDeque<() -> HttpResponse>>()

    /** Every request sent so far, in order. */
    val requests: List<HttpRequest> get() = synchronized(lock) { _requests.toList() }

    fun on(method: String, pathAndQuery: String, vararg answers: () -> HttpResponse) {
        synchronized(lock) { routes.getOrPut("$method $pathAndQuery") { ArrayDeque() }.addAll(answers) }
    }

    fun count(method: String, pathAndQuery: String): Int = requests.count { key(it) == "$method $pathAndQuery" }

    override fun execute(request: HttpRequest): HttpResponse {
        if (delayMs > 0) Thread.sleep(delayMs)
        val answer = synchronized(lock) {
            _requests += request
            val queue = routes[key(request)] ?: error("No answer scripted for ${key(request)}")
            if (queue.size > 1) queue.removeFirst() else queue.first()
        }
        return answer()
    }

    private fun key(request: HttpRequest): String {
        val path = request.url.substringAfter("://").let { "/" + it.substringAfter('/', "") }
        return "${request.method} $path"
    }

    companion object {
        fun respond(status: Int, body: String): () -> HttpResponse = { HttpResponse(status, body) }
        /** No network at all (what the real transport reports for a fast DNS failure). */
        fun offline(): () -> HttpResponse = { throw NetworkFailureException(NetworkFailure.NoNetwork, IOException("offline")) }

        /** The network is up but the DNS lookup timed out (seen on the SM-A176B, A1 hand checks). */
        fun dnsTimeout(): () -> HttpResponse = { throw NetworkFailureException(NetworkFailure.DnsFailed, java.net.UnknownHostException("timeout")) }

        /** A kept-alive connection that Android killed while the app was in the background. */
        fun connectionLost(): () -> HttpResponse = { throw NetworkFailureException(NetworkFailure.ConnectionLost, java.net.SocketException("Software caused connection abort")) }

        fun envelope(data: String?, opCode: String, message: String = "Server message.") =
            """{"data":${data ?: "null"},"feedback":{"opCode":"$opCode","message":"$message"}}"""

        fun tokens(access: String, refresh: String, expiresIn: Long = 3600) =
            """{"access_token":"$access","token_type":"bearer","expires_in":$expiresIn,"refresh_token":"$refresh","user":{"id":"u","email":"someone@example.com"}}"""

        const val NOTICE = """{"uuid":"392269ae-8923-4a41-9e93-8ede1a7f8ef9","version":"1.0","url":"/privacy","effectiveAt":"2026-10-31T16:00:00+00:00"}"""
        const val NOTICE_V2 = """{"uuid":"11111111-2222-4333-8444-555555555555","version":"1.1","url":"/privacy","effectiveAt":"2026-12-10T00:00:00+08:00"}"""

        fun profile(
            name: String = "Maria",
            consentCurrent: Boolean = false,
            acceptedVersion: String? = null,
            attribution: String = "display_name",
        ) = """{"displayName":"$name","role":"contributor","attributionPreference":"$attribution",""" +
            """"consentPolicyVersion":${acceptedVersion?.let { "\"$it\"" } ?: "null"},""" +
            """"consentRecordedAt":${if (acceptedVersion != null) "\"2026-12-01T00:00:00+00:00\"" else "null"},""" +
            """"consentCurrent":$consentCurrent}"""
    }
}
