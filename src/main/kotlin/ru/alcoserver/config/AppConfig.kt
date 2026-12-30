package ru.alcoserver.config

import com.typesafe.config.Config
import com.typesafe.config.ConfigFactory
import java.io.File
import java.nio.file.Path
import java.nio.file.Paths

object AppConfig {
    private val config: Config = loadConfig()

    private fun loadConfig(): Config {
        val base = ConfigFactory.load()
        val localFile = File("application.local.conf")
        return if (localFile.exists()) {
            ConfigFactory.parseFile(localFile).withFallback(base).resolve()
        } else {
            base
        }
    }

    val serverPort: Int = config.getInt("ktor.deployment.port")
    val serverHost: String = config.getString("ktor.deployment.host")

    val firebaseConfigPath: String = resolveFirebaseConfigPath()

    val cloudProjectNumber: Long = config.getLong("google.cloud.project-number")

    /** Проект Firebase: нужен Admin SDK для проверки ID-токенов загрузки аватаров. */
    val firebaseProjectId: String = System.getenv("FIREBASE_PROJECT_ID")
        ?: config.stringOrDefault("firebase.project-id", "alcocalendar")

    /**
     * Медиа вместо Firebase Storage: публичный базовый URL и каталог на диске.
     * URL обязан быть доступен без авторизации — по нему картинку скачивает
     * системный загрузчик уведомлений.
     */
    val mediaBaseUrl: String = config.stringOrDefault("media.base-url", "https://alcoserver.ru:3344")
    val mediaDir: Path = Paths.get(config.stringOrDefault("media.dir", "media"))

    val appCheckMode: AppCheckMode = AppCheckMode.fromValue(
        System.getenv("APP_CHECK_MODE") ?: config.stringOrDefault("app-check.mode", "monitor")
    )

    /**
     * Verified email (Digital Credentials).
     *
     * `issuer` и `jwks-url` — единственный доверенный эмитент документа; `audiences` —
     * допустимые получатели предъявления (пустой список отключает проверку `aud`, что
     * соответствует unsigned `dc_api` без `client_id`). `require-fresh-email` — аварийный
     * рубильник: при `true` запрещает вход по не-`gmail.com` адресам (Google не даёт для них
     * freshness-claim). По умолчанию выключен, поэтому подходит любая подтверждённая почта.
     */
    val verifiedEmailEnabled: Boolean = config.booleanOrDefault("verified-email.enabled", true)
    val verifiedEmailIssuer: String = config.stringOrDefault(
        "verified-email.issuer",
        "https://verifiablecredentials-pa.googleapis.com"
    )
    val verifiedEmailJwksUrl: String = config.stringOrDefault(
        "verified-email.jwks-url",
        "https://verifiablecredentials-pa.googleapis.com/.well-known/vc-public-jwks"
    )
    val verifiedEmailCredentialType: String = config.stringOrDefault(
        "verified-email.credential-type",
        "UserInfoCredential"
    )
    val verifiedEmailRequireFresh: Boolean = config.booleanOrDefault(
        "verified-email.require-fresh-email",
        false
    )
    val verifiedEmailChallengeTtlSeconds: Long = config.longOrDefault(
        "verified-email.challenge-ttl-seconds",
        300L
    )
    val verifiedEmailAudiences: Set<String> = if (config.hasPath("verified-email.audiences")) {
        config.getStringList("verified-email.audiences").filter(String::isNotBlank).toSet()
    } else {
        emptySet()
    }

    /**
     * Passkey (WebAuthn).
     *
     * `rp-id` — домен, к которому привязан ключ: `rpIdHash` в ответе аутентификатора обязан
     * совпадать с его SHA-256. `allowed-origins` — допустимые `origin` из `clientDataJSON`
     * (`android:apk-key-hash:<hash сертификата>` для Credential Manager, `https://<host>` для web);
     * пустой список отключает проверку origin.
     */
    val passkeyEnabled: Boolean = config.booleanOrDefault("passkey.enabled", true)
    val passkeyRpId: String = config.stringOrDefault("passkey.rp-id", "alcoserver.ru")
    val passkeyRpName: String = config.stringOrDefault("passkey.rp-name", "Alco Calendar")
    val passkeyAllowedOrigins: Set<String> = if (config.hasPath("passkey.allowed-origins")) {
        config.getStringList("passkey.allowed-origins").filter(String::isNotBlank).toSet()
    } else {
        emptySet()
    }
    val passkeyChallengeTtlSeconds: Long = config.longOrDefault(
        "passkey.challenge-ttl-seconds",
        300L
    )

    /** Публичная конфигурация Firebase Web для сайта и страницы входа админки. */
    val firebaseWeb: FirebaseWebConfig = FirebaseWebConfig(
        apiKey = config.stringOrDefault("firebase-web.api-key", ""),
        authDomain = config.stringOrDefault("firebase-web.auth-domain", ""),
        projectId = config.stringOrDefault("firebase-web.project-id", ""),
        storageBucket = config.stringOrDefault("firebase-web.storage-bucket", ""),
        messagingSenderId = config.stringOrDefault("firebase-web.messaging-sender-id", ""),
        appId = config.stringOrDefault("firebase-web.app-id", ""),
        measurementId = config.stringOrDefault("firebase-web.measurement-id", ""),
        appCheckSiteKey = config.stringOrDefault("firebase-web.app-check-site-key", ""),
    )

    /** Каталог данных оптимизатора на диске сервера (SQLite-кэш, бэкапы, uploads). */
    val optimizerDataDir: Path = Paths.get(config.stringOrDefault("optimizer.data-dir", "optimizer"))

    /** Внешний файл списка администраторов админки; перечитывается при каждой проверке. */
    val optimizerAdminsFile: Path = Paths.get(config.stringOrDefault("optimizer.admins-file", "optimizer-admins.txt"))

    val yookassaShopId: String = config.getString("yookassa.shop-id")
    val yookassaSecretKey: String = config.getString("yookassa.secret-key")
    val yookassaClientPublicKey: String = config.getString("yookassa.client-public-key")

    val appleTeamId: String? = config.stringOrNull("apple.team-id")
    val appleBundleId: String? = config.stringOrNull("apple.bundle-id")
    val appleDeviceCheckKeyPath: String? = config.stringOrNull("apple.devicecheck-key-path")
    val appCheckJwksUrl: String = config.stringOrDefault(
        "apple.app-check-jwks",
        "https://firebaseappcheck.googleapis.com/v1/jwks"
    )

    /**
     * App Attest relies on the relying-party identifier `{teamID}.{bundleID}`.
     * Returns `null` when the Apple configuration is not provided, so native
     * App Attest verification can be skipped in favour of the App Check proxy.
     */
    val appleAppIdentifier: String? = run {
        val teamId = appleTeamId
        val bundleId = appleBundleId
        if (teamId.isNullOrBlank() || bundleId.isNullOrBlank()) null else "$teamId.$bundleId"
    }

    private fun Config.stringOrNull(path: String): String? =
        if (hasPath(path)) getString(path) else null

    private fun Config.stringOrDefault(path: String, default: String): String =
        if (hasPath(path)) getString(path) else default

    private fun Config.booleanOrDefault(path: String, default: Boolean): Boolean =
        if (hasPath(path)) getBoolean(path) else default

    private fun Config.longOrDefault(path: String, default: Long): Long =
        if (hasPath(path)) getLong(path) else default

    private fun resolveFirebaseConfigPath(): String {
        val envPath = System.getenv("FIREBASE_CONFIG_PATH")
        if (envPath != null && File(envPath).exists()) {
            return envPath
        }

        val systemProperty = System.getProperty("firebase.config.path")
        if (systemProperty != null && File(systemProperty).exists()) {
            return systemProperty
        }

        val configPath = if (config.hasPath("firebase.config.path")) {
            config.getString("firebase.config.path")
        } else {
            "config/firebase-service-account.json"
        }

        val possiblePaths = listOf(
            Paths.get(configPath),
            Paths.get("config", "firebase-service-account.json"),
            Paths.get("..", "config", "firebase-service-account.json"),
            Paths.get(System.getProperty("user.dir"), "config", "firebase-service-account.json"),
            Paths.get(System.getProperty("user.dir"), configPath)
        )

        for (path in possiblePaths) {
            val file = path.toFile()
            if (file.exists()) {
                println("Firebase config found at: ${path.toAbsolutePath()}")
                return path.toAbsolutePath().toString()
            }
        }

        val defaultPath = Paths.get("config", "firebase-service-account.json").toAbsolutePath()
        println("=".repeat(60))
        println("WARNING: Firebase configuration file not found!")
        println("Expected locations:")
        possiblePaths.forEach { path ->
            println("  - ${path.toAbsolutePath()}")
        }
        println()
        println("To fix this:")
        println("1. Go to Firebase Console > Project Settings > Service Accounts")
        println("2. Generate new private key")
        println("3. Save as 'firebase-service-account.json'")
        println("4. Place it in one of the locations above")
        println("=".repeat(60))

        return defaultPath.toString()
    }
}

/** Публичные параметры Firebase Web (не являются приватными ключами). */
data class FirebaseWebConfig(
    val apiKey: String,
    val authDomain: String,
    val projectId: String,
    val storageBucket: String,
    val messagingSenderId: String,
    val appId: String,
    val measurementId: String,
    val appCheckSiteKey: String,
)
