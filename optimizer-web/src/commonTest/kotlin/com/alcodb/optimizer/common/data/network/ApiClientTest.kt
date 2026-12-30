package com.alcodb.optimizer.common.data.network

import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.common.domain.utils.Result
import com.alcodb.optimizer.feature_scan.data.repository.HttpLocalDatabaseBackupRepository
import com.alcodb.optimizer.feature_scan.data.repository.HttpScanCacheRepository
import com.alcodb.optimizer.feature_scan.data.repository.HttpScanRepository
import com.alcodb.optimizer.feature_scan.domain.models.BackupFile
import com.alcodb.optimizer.feature_scan.domain.models.CachedDocument
import com.alcodb.optimizer.feature_scan.domain.utils.ScanError
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ApiClientTest {
    private fun <T> successValue(result: Result<T, Error>): T? = when (result) {
        is Result.Success -> result.data
        is Result.Error -> null
    }

    private fun errorValue(result: Result<*, Error>): Error? = when (result) {
        is Result.Success -> null
        is Result.Error -> result.error
    }

    private fun apiClient(
        handler: io.ktor.client.engine.mock.MockRequestHandleScope.(io.ktor.client.request.HttpRequestData) -> io.ktor.client.request.HttpResponseData,
    ): ApiClient {
        val engine = MockEngine { request -> handler(request) }
        return ApiClient(
            baseUrl = "http://localhost",
            http = HttpClient(engine) {
                install(ContentNegotiation) { json(apiJson) }
            },
        )
    }

    @Test
    fun scanRepositoryReadsDeletionLog() = runTest {
        val api = apiClient {
            respond(
                content = """{"items":["one","two"]}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val repository = HttpScanRepository(api)
        val result = repository.getDeletionLog().first()
        assertEquals(listOf("one", "two"), result)
    }

    @Test
    fun scanRepositoryMapsServerErrorCode() = runTest {
        val api = apiClient {
            respond(
                content = """{"error":"FirebaseNotInitialized"}""",
                status = HttpStatusCode.InternalServerError,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val repository = HttpScanRepository(api)
        val result = repository.startScan(100)
        assertEquals(ScanError.FirebaseNotInitialized, errorValue(result))
    }

    @Test
    fun cacheRepositoryParsesDocument() = runTest {
        val api = apiClient { request ->
            assertEquals("http://localhost/admin/api/cache/document", request.url.toString())
            assertEquals(HttpMethod.Post, request.method)
            respond(
                content = """{"document":{"path":"a/b","payload":"{}"}}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val repository = HttpScanCacheRepository(api)
        val result = repository.document("a/b")
        assertEquals(CachedDocument("a/b", "{}", false), successValue(result))
    }

    @Test
    fun backupRepositoryUploadsFileAsMultipart() = runTest {
        var contentType = ""
        val api = apiClient { request ->
            contentType = request.body.contentType?.toString().orEmpty()
            assertTrue(request.url.encodedPath.endsWith("/admin/api/database/validate-upload"))
            respond(
                content = """{"ok":true}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val repository = HttpLocalDatabaseBackupRepository(api)
        val result = repository.validateBackupFile(BackupFile("backup.db", byteArrayOf(1, 2, 3)))
        assertEquals(Unit, successValue(result))
        assertTrue(contentType.startsWith("multipart/form-data"))
    }
}
