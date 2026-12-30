package com.alcodb.optimizer.common.data.network

import com.alcodb.optimizer.common.domain.utils.DataError
import com.alcodb.optimizer.common.domain.utils.EmptyResult
import com.alcodb.optimizer.common.domain.utils.EmptySuccessResult
import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.common.domain.utils.Result
import com.alcodb.optimizer.feature_scan.domain.models.BackupFile
import com.alcodb.optimizer.feature_scan.domain.utils.ScanError
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import ru.alcoserver.optimizer.api.ApiErrorDto
import ru.alcoserver.optimizer.api.MessageResponse

internal val apiJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

internal class ApiClient(
    internal val baseUrl: String,
    internal val http: HttpClient,
) {
    internal fun url(path: String): String = baseUrl.trimEnd('/') + path

    internal suspend fun errorFrom(response: HttpResponse): Error {
        val text = runCatching { response.bodyAsText() }.getOrDefault("")
        val name = runCatching { apiJson.decodeFromString<ApiErrorDto>(text).error }.getOrNull()
        return mapError(name)
    }
}

internal fun mapError(name: String?): Error {
    if (name == null) return DataError.Unavailable
    ScanError.entries.firstOrNull { it.name == name }?.let { return it }
    DataError.entries.firstOrNull { it.name == name }?.let { return it }
    return DataError.Unavailable
}

internal suspend inline fun <reified T> ApiClient.getResult(path: String): Result<T, Error> {
    return try {
        val response = http.get(url(path))
        if (response.status.isSuccess()) {
            Result.Success(response.body<T>())
        } else {
            Result.Error(errorFrom(response))
        }
    } catch (_: Exception) {
        Result.Error(DataError.Unavailable)
    }
}

internal suspend inline fun <reified B, reified T> ApiClient.postResult(
    path: String,
    body: B,
): Result<T, Error> {
    return try {
        val response = http.post(url(path)) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        if (response.status.isSuccess()) {
            Result.Success(response.body<T>())
        } else {
            Result.Error(errorFrom(response))
        }
    } catch (_: Exception) {
        Result.Error(DataError.Unavailable)
    }
}

internal suspend fun ApiClient.postEmpty(path: String): EmptyResult<Error> {
    return try {
        val response = http.post(url(path)) {
            contentType(ContentType.Application.Json)
            setBody(MessageResponse())
        }
        if (response.status.isSuccess()) {
            EmptySuccessResult
        } else {
            Result.Error(errorFrom(response))
        }
    } catch (_: Exception) {
        Result.Error(DataError.Unavailable)
    }
}

internal suspend inline fun <reified B> ApiClient.postEmptyBody(path: String, body: B): EmptyResult<Error> {
    return try {
        val response = http.post(url(path)) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        if (response.status.isSuccess()) {
            EmptySuccessResult
        } else {
            Result.Error(errorFrom(response))
        }
    } catch (_: Exception) {
        Result.Error(DataError.Unavailable)
    }
}

internal suspend fun ApiClient.uploadBackupFile(
    path: String,
    file: BackupFile,
    query: String = "",
): EmptyResult<Error> {
    return try {
        val target = url(path + query)
        val response = http.submitFormWithBinaryData(
            url = target,
            formData = formData {
                append(
                    key = "file",
                    value = file.bytes,
                    headers = Headers.build {
                        append(HttpHeaders.ContentType, "application/octet-stream")
                        append(HttpHeaders.ContentDisposition, "filename=\"${file.name}\"")
                    },
                )
            },
        )
        if (response.status.isSuccess()) {
            EmptySuccessResult
        } else {
            Result.Error(errorFrom(response))
        }
    } catch (_: Exception) {
        Result.Error(DataError.Unavailable)
    }
}
