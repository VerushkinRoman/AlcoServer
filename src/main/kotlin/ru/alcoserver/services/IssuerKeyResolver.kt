package ru.alcoserver.services

import com.nimbusds.jose.jwk.JWK
import com.nimbusds.jose.jwk.JWKSet
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.slf4j.LoggerFactory
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Публичный ключ issuer'а, которым подписан SD-JWT.
 *
 * `null` означает, что ключ не найден (неизвестный issuer или неизвестный `kid`): подпись
 * в этом случае не проверяется «на доверии» и credential отклоняется.
 */
internal interface IssuerKeyResolver {
    suspend fun resolve(issuer: String, keyId: String?): JWK?
}

/** Доверенный issuer и адрес его JWKS. */
internal data class TrustedIssuerKeySource(
    val issuer: String,
    val jwksUrl: String,
)

/**
 * Резолвер ключей issuer'а по JWKS.
 *
 * Кэширует набор ключей на [cacheTtl], потому что проверка credential происходит редко и
 * подпись каждого документа не должна тянуть JWKS по сети. При неизвестном `kid` набор
 * перечитывается не чаще [minRefreshInterval]: ротация ключей на стороне issuer'а должна
 * подхватываться, а поток запросов с выдуманным `kid` — нет.
 */
internal class HttpIssuerKeyResolver(
    private val httpClient: HttpClient,
    private val sources: List<TrustedIssuerKeySource>,
    private val cacheTtl: Duration = 1.minutes,
    private val minRefreshInterval: Duration = 30.seconds,
    private val clock: () -> Instant = { Instant.now() },
) : IssuerKeyResolver {
    private val logger = LoggerFactory.getLogger(HttpIssuerKeyResolver::class.java)
    private val sourcesByIssuer = sources.associateBy { it.issuer }
    private val mutex = Mutex()
    private val cache = mutableMapOf<String, CachedKeySet>()

    override suspend fun resolve(issuer: String, keyId: String?): JWK? {
        val source = sourcesByIssuer[issuer] ?: return null
        val cached = mutex.withLock { cache[source.issuer] }
        val fromCache = cached?.keys?.getKeyByKeyId(keyId)
        if (fromCache != null && !cached.isExpired()) return fromCache

        // Кэш пуст, ключ неизвестен или набор устарел: обновляем, но не чаще, чем разрешено.
        if (cached != null && !cached.canRefresh()) return null
        val refreshed = mutex.withLock {
            val current = cache[source.issuer]
            if (current != null && !current.canRefresh()) return@withLock current
            fetch(source)?.also { cache[source.issuer] = it }
        } ?: return null
        return refreshed.keys.getKeyByKeyId(keyId) ?: refreshed.keys.keys.singleOrNull()
    }

    private suspend fun fetch(source: TrustedIssuerKeySource): CachedKeySet? = try {
        val body = httpClient.get(source.jwksUrl).bodyAsText()
        CachedKeySet(keys = JWKSet.parse(body), fetchedAt = clock())
    } catch (e: Exception) {
        logger.warn("Failed to fetch issuer JWKS from {}: {}", source.jwksUrl, e.message)
        null
    }

    private inner class CachedKeySet(
        val keys: JWKSet,
        private val fetchedAt: Instant,
    ) {
        fun isExpired(): Boolean = clock().isAfter(fetchedAt.plusMillis(cacheTtl.inWholeMilliseconds))

        fun canRefresh(): Boolean =
            !clock().isBefore(fetchedAt.plusMillis(minRefreshInterval.inWholeMilliseconds))
    }
}
