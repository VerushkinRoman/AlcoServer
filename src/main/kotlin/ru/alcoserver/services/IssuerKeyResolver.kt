package ru.alcoserver.services

import com.nimbusds.jose.JWSAlgorithm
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
    suspend fun resolve(issuer: String, keyId: String?, algorithm: JWSAlgorithm? = null): JWK?

    /**
     * Все ключи issuer'а (для случаев, когда документ подписан без `kid` и нужно
     * перебрать ключи, пока подпись не совпадёт).
     */
    suspend fun resolveAll(issuer: String, algorithm: JWSAlgorithm? = null): List<JWK> =
        listOfNotNull(resolve(issuer, null, algorithm))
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

    override suspend fun resolve(issuer: String, keyId: String?, algorithm: JWSAlgorithm?): JWK? {
        val source = sourcesByIssuer[issuer] ?: return null
        val cached = mutex.withLock { cache[source.issuer] }
        val fromCache = cached?.keys?.let { selectKey(it, keyId, algorithm) }
        if (fromCache != null && !cached.isExpired()) return fromCache

        // Кэш пуст, ключ неизвестен или набор устарел: обновляем, но не чаще, чем разрешено.
        if (cached != null && !cached.canRefresh()) return null
        val refreshed = mutex.withLock {
            val current = cache[source.issuer]
            if (current != null && !current.canRefresh()) return@withLock current
            fetch(source)?.also { cache[source.issuer] = it }
        } ?: return null
        return selectKey(refreshed.keys, keyId, algorithm) ?: refreshed.keys.keys.singleOrNull()
    }

    override suspend fun resolveAll(issuer: String, algorithm: JWSAlgorithm?): List<JWK> {
        val source = sourcesByIssuer[issuer] ?: return emptyList()
        val cached = mutex.withLock { cache[source.issuer] }
        val current = cached?.takeIf { !it.isExpired() } ?: run {
            if (cached != null && !cached.canRefresh()) return emptyList()
            mutex.withLock {
                val cur = cache[source.issuer]
                if (cur != null && !cur.canRefresh()) return@withLock cur
                fetch(source)?.also { cache[source.issuer] = it }
            }
        }
        val set = current?.keys ?: return emptyList()
        return set.keys.filter { jwk ->
            (algorithm == null || jwk.algorithm?.name == algorithm.name) &&
                (jwk.keyUse == null || jwk.keyUse.value == "sig")
        }.ifEmpty { set.keys.toList() }
    }

    /**
     * Выбирает ключ issuer'а: по `kid`, если он задан; иначе — первый ключ с подходящим
     * алгоритмом и `use=sig` (Google публикует ключи без `kid`).
     */
    private fun selectKey(set: JWKSet, keyId: String?, algorithm: JWSAlgorithm?): JWK? {
        if (keyId != null) return set.getKeyByKeyId(keyId)
        val candidates = set.keys.filter { jwk ->
            (algorithm == null || jwk.algorithm?.name == algorithm.name) &&
                (jwk.keyUse == null || jwk.keyUse.value == "sig")
        }
        return candidates.firstOrNull()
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
