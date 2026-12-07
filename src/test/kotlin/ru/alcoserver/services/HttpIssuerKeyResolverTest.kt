package ru.alcoserver.services

import com.nimbusds.jose.jwk.Curve
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.gen.ECKeyGenerator
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class HttpIssuerKeyResolverTest {
    private val issuer = "https://issuer.example"
    private val key = ECKeyGenerator(Curve.P_256).keyID("key-1").generate()
    private var now: Instant = Instant.parse("2026-12-07T10:00:00Z")
    private var requests = 0

    private fun client(payload: () -> String): HttpClient = HttpClient(
        MockEngine {
            requests++
            respond(
                content = payload(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
    )

    private fun resolver(httpClient: HttpClient) = HttpIssuerKeyResolver(
        httpClient = httpClient,
        sources = listOf(TrustedIssuerKeySource(issuer = issuer, jwksUrl = "$issuer/jwks")),
        cacheTtl = 1.minutes,
        minRefreshInterval = 30.seconds,
        clock = { now },
    )

    @Test
    fun `resolves issuer key by kid`() {
        runBlocking {
            val resolver = resolver(client { JWKSet(key.toPublicJWK()).toString() })

            assertNotNull(resolver.resolve(issuer, "key-1"))
        }
    }

    @Test
    fun `unknown issuer is rejected without a network request`() {
        runBlocking {
            val resolver = resolver(client { JWKSet(key.toPublicJWK()).toString() })

            assertNull(resolver.resolve("https://evil.example", "key-1"))
            assertEquals(0, requests)
        }
    }

    @Test
    fun `rotated key is picked up after the refresh window`() {
        runBlocking {
            val rotated = ECKeyGenerator(Curve.P_256).keyID("key-2").generate()
            val resolver = resolver(
                client {
                    // До ротации в JWKS только первый ключ, после неё появляется второй.
                    if (requests == 1) {
                        JWKSet(key.toPublicJWK()).toString()
                    } else {
                        JWKSet(listOf(key.toPublicJWK(), rotated.toPublicJWK())).toString()
                    }
                }
            )

            assertNotNull(resolver.resolve(issuer, "key-1"))
            // Внутри окна обновления неизвестный kid не должен тянуть JWKS повторно.
            assertNull(resolver.resolve(issuer, "key-2"))
            now = now.plusSeconds(31)
            assertNotNull(resolver.resolve(issuer, "key-2"))
        }
    }
}
