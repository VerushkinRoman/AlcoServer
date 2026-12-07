package ru.alcoserver.routes

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import org.slf4j.LoggerFactory
import ru.alcoserver.models.PasskeyAuthenticationOptionsResponse
import ru.alcoserver.models.PasskeyAuthenticationResponse
import ru.alcoserver.models.PasskeyAuthenticationVerifyRequest
import ru.alcoserver.models.PasskeyErrorResponse
import ru.alcoserver.models.PasskeyFailureCode
import ru.alcoserver.models.PasskeyListResponse
import ru.alcoserver.models.PasskeyRegistrationOptionsResponse
import ru.alcoserver.models.PasskeyRegistrationResponse
import ru.alcoserver.models.PasskeyRegistrationVerifyRequest
import ru.alcoserver.models.PasskeyRevokeRequest
import ru.alcoserver.models.PasskeyRevokeResponse
import ru.alcoserver.routes.APIConstants.API_PATH
import ru.alcoserver.services.PasskeyOutcome
import ru.alcoserver.services.PasskeyService

private const val IDENTITY_PATH = "/identity/passkey"
private const val REGISTRATION_OPTIONS_PATH = "/registration-options"
private const val REGISTER_PATH = "/register"
private const val AUTHENTICATION_OPTIONS_PATH = "/authentication-options"
private const val AUTHENTICATE_PATH = "/authenticate"
private const val CREDENTIALS_PATH = "/credentials"
private const val REVOKE_PATH = "/revoke"

/**
 * Passkey-эндпоинты.
 *
 * Создание ключа требует авторизации Firebase ID-токеном (владелец аккаунта), вход по ключу —
 * нет: аккаунт определяется самим credential. Список ключей и отвязка тоже требуют токена:
 * ключи выбираются по uid из токена, а не по значениям тела. App Check-plugin закрывает все
 * пути под `/api`. Одинаково для всех шести эндпоинтов.
 */
internal fun Route.passkeyRoute(
    service: PasskeyService,
    verifyIdTokenUid: (String?) -> String?,
) {
    val logger = LoggerFactory.getLogger("PasskeyRoute")

    route(API_PATH + IDENTITY_PATH) {
        post(REGISTRATION_OPTIONS_PATH) {
            val uid = verifyIdTokenUid(call.request.headers[HttpHeaders.Authorization])
            if (uid == null) {
                call.respond(HttpStatusCode.Unauthorized, PasskeyErrorResponse(
                    error = "Sign-in required",
                    code = PasskeyFailureCode.Unauthorized.value,
                ))
                return@post
            }
            logger.info("Passkey registration options requested")
            when (val outcome = service.registrationOptions(uid)) {
                is PasskeyOutcome.Success -> call.respond(
                    HttpStatusCode.OK,
                    outcome.value as PasskeyRegistrationOptionsResponse,
                )

                is PasskeyOutcome.Failure -> call.respond(
                    outcome.code.toHttpStatus(),
                    outcome.toErrorResponse(),
                )
            }
        }

        post(REGISTER_PATH) {
            val uid = verifyIdTokenUid(call.request.headers[HttpHeaders.Authorization])
            if (uid == null) {
                call.respond(HttpStatusCode.Unauthorized, PasskeyErrorResponse(
                    error = "Sign-in required",
                    code = PasskeyFailureCode.Unauthorized.value,
                ))
                return@post
            }
            val request = try {
                call.receive<PasskeyRegistrationVerifyRequest>()
            } catch (_: Exception) {
                call.respond(HttpStatusCode.BadRequest, PasskeyErrorResponse(
                    error = "Invalid request body",
                    code = PasskeyFailureCode.InvalidRequest.value,
                ))
                return@post
            }
            when (val outcome = service.verifyRegistration(uid, request)) {
                is PasskeyOutcome.Success -> {
                    logger.info("Passkey registered")
                    call.respond(
                        HttpStatusCode.OK,
                        outcome.value as PasskeyRegistrationResponse,
                    )
                }

                is PasskeyOutcome.Failure -> {
                    logger.warn("Passkey registration failed: {}", outcome.code.value)
                    call.respond(outcome.code.toHttpStatus(), outcome.toErrorResponse())
                }
            }
        }

        post(AUTHENTICATION_OPTIONS_PATH) {
            logger.info("Passkey authentication options requested")
            when (val outcome = service.authenticationOptions()) {
                is PasskeyOutcome.Success -> call.respond(
                    HttpStatusCode.OK,
                    outcome.value as PasskeyAuthenticationOptionsResponse,
                )

                is PasskeyOutcome.Failure -> call.respond(
                    outcome.code.toHttpStatus(),
                    outcome.toErrorResponse(),
                )
            }
        }

        post(AUTHENTICATE_PATH) {
            val request = try {
                call.receive<PasskeyAuthenticationVerifyRequest>()
            } catch (_: Exception) {
                call.respond(HttpStatusCode.BadRequest, PasskeyErrorResponse(
                    error = "Invalid request body",
                    code = PasskeyFailureCode.InvalidRequest.value,
                ))
                return@post
            }
            when (val outcome = service.verifyAuthentication(request)) {
                is PasskeyOutcome.Success -> {
                    logger.info("Passkey authentication accepted")
                    call.respond(
                        HttpStatusCode.OK,
                        outcome.value as PasskeyAuthenticationResponse,
                    )
                }

                is PasskeyOutcome.Failure -> {
                    logger.warn("Passkey authentication failed: {}", outcome.code.value)
                    call.respond(outcome.code.toHttpStatus(), outcome.toErrorResponse())
                }
            }
        }

        get(CREDENTIALS_PATH) {
            val uid = verifyIdTokenUid(call.request.headers[HttpHeaders.Authorization])
            if (uid == null) {
                call.respond(HttpStatusCode.Unauthorized, PasskeyErrorResponse(
                    error = "Sign-in required",
                    code = PasskeyFailureCode.Unauthorized.value,
                ))
                return@get
            }
            when (val outcome = service.list(uid)) {
                is PasskeyOutcome.Success -> call.respond(
                    HttpStatusCode.OK,
                    outcome.value as PasskeyListResponse,
                )

                is PasskeyOutcome.Failure -> call.respond(
                    outcome.code.toHttpStatus(),
                    outcome.toErrorResponse(),
                )
            }
        }

        post(REVOKE_PATH) {
            val uid = verifyIdTokenUid(call.request.headers[HttpHeaders.Authorization])
            if (uid == null) {
                call.respond(HttpStatusCode.Unauthorized, PasskeyErrorResponse(
                    error = "Sign-in required",
                    code = PasskeyFailureCode.Unauthorized.value,
                ))
                return@post
            }
            val request = try {
                call.receive<PasskeyRevokeRequest>()
            } catch (_: Exception) {
                call.respond(HttpStatusCode.BadRequest, PasskeyErrorResponse(
                    error = "Invalid request body",
                    code = PasskeyFailureCode.InvalidRequest.value,
                ))
                return@post
            }
            when (val outcome = service.revoke(uid, request)) {
                is PasskeyOutcome.Success -> {
                    logger.info("Passkey revoked")
                    call.respond(
                        HttpStatusCode.OK,
                        outcome.value as PasskeyRevokeResponse,
                    )
                }

                is PasskeyOutcome.Failure -> {
                    logger.warn("Passkey revoke failed: {}", outcome.code.value)
                    call.respond(outcome.code.toHttpStatus(), outcome.toErrorResponse())
                }
            }
        }
    }
}

private fun PasskeyOutcome.Failure.toErrorResponse(): PasskeyErrorResponse =
    PasskeyErrorResponse(error = reason ?: code.value, code = code.value)

private fun PasskeyFailureCode.toHttpStatus(): HttpStatusCode = when (this) {
    PasskeyFailureCode.Disabled -> HttpStatusCode.ServiceUnavailable
    PasskeyFailureCode.Unauthorized -> HttpStatusCode.Unauthorized
    PasskeyFailureCode.AccountLookupFailed -> HttpStatusCode.InternalServerError
    PasskeyFailureCode.ChallengeUnknown -> HttpStatusCode.Conflict
    PasskeyFailureCode.CredentialUnknown -> HttpStatusCode.NotFound
    else -> HttpStatusCode.BadRequest
}
