plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ktor)
    alias(libs.plugins.shadow)
    alias(libs.plugins.sqldelight)
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
    application
}

group = "ru.alcoserver"
version = "1.0.0"

application {
    mainClass.set("ru.alcoserver.ApplicationKt")
    applicationDefaultJvmArgs = listOf("-Xmx512m", "--enable-native-access=ALL-UNNAMED")
}

repositories {
    mavenCentral()
}

sqldelight {
    databases {
        create("OptimizerDatabase") {
            packageName.set("ru.alcoserver.optimizer.db")
        }
    }
}

dependencies {
    implementation(project(":optimizer-api"))

    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.server.forwarded.header)

    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.auth)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.client.logging)

    implementation(libs.kotlinx.serialization.json)

    implementation(libs.google.play.integrity)

    implementation(libs.firebase.admin)

    implementation(libs.nimbus.jose.jwt)
    implementation(libs.tink)

    implementation(libs.logback.classic)

    implementation(libs.kotlinx.coroutines.core)

    implementation(libs.kotlinx.datetime)

    implementation(libs.sqldelight.runtime)
    implementation(libs.sqldelight.sqlite.driver)
    implementation(libs.multiplatformSettings.noArgs)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.mock)
}

tasks.withType<Test>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

tasks.withType<JavaExec>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

tasks.shadowJar {
    manifest {
        attributes["Enable-Native-Access"] = "ALL-UNNAMED"
    }
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

// Копирование wasm-бандла веб-интерфейса в ресурсы сервера admin/app/.
val copyOptimizerWeb = tasks.register<Copy>("copyOptimizerWeb") {
    dependsOn(":optimizer-web:wasmJsBrowserDistribution")
    val target = layout.projectDirectory.dir("src/main/resources/admin/app")
    doFirst {
        delete(target)
    }
    from(project(":optimizer-web").layout.buildDirectory.dir("dist/wasmJs/productionExecutable"))
    into(target)
}

tasks.named<ProcessResources>("processResources") {
    dependsOn(copyOptimizerWeb)
}
