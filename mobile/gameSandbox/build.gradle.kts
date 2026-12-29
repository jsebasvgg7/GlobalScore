import java.util.Base64
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

val testConfig = providers.fileContents(rootProject.layout.projectDirectory.file("../.env.bold-test.local"))
    .asText.orElse("").get().lineSequence()
    .filter { !it.trimStart().startsWith("#") }
    .map { it.split('=', limit = 2) }
    .filter { it.size == 2 }
    .associate { it[0].trim() to it[1].trim().trim('"', '\'') }
val testUrl = testConfig["VITE_SUPABASE_URL"].orEmpty()
val testKey = testConfig["VITE_SUPABASE_ANON_KEY"].orEmpty()
val expectedUrl = "https://gagshqbqyrxdobfmmuog.supabase.co"
val validConfig = testUrl == expectedUrl &&
    (testKey.matches(Regex("sb_publishable_[A-Za-z0-9_-]+")) || runCatching {
        val parts = testKey.split('.')
        parts.size == 3 && testKey.matches(Regex("[A-Za-z0-9_-]+[.][A-Za-z0-9_-]+[.][A-Za-z0-9_-]+")) && Regex("\"role\"\\s*:\\s*\"anon\"").containsMatchIn(
            Base64.getUrlDecoder().decode(parts[1]).decodeToString()
        ) && Regex("\"ref\"\\s*:\\s*\"gagshqbqyrxdobfmmuog\"").containsMatchIn(
            Base64.getUrlDecoder().decode(parts[1]).decodeToString()
        )
    }.getOrDefault(false))

abstract class ValidateGameTestConfig : DefaultTask() {
    @get:Input
    abstract val valid: Property<Boolean>

    @TaskAction
    fun validate() {
        check(valid.get()) {
            "Configura .env.bold-test.local con la URL de globalscore-test y su clave pública. No se permite producción."
        }
    }
}

val validateGameTestConfig by tasks.registering(ValidateGameTestConfig::class) {
    valid.set(validConfig)
}

tasks.named("preBuild") { dependsOn(validateGameTestConfig) }

kotlin {
    compilerOptions { jvmTarget = JvmTarget.JVM_11 }
}

android {
    namespace = "me.globalscore.game.sandbox"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    defaultConfig {
        applicationId = "me.globalscore.game.sandbox"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0-test"
        buildConfigField("String", "SUPABASE_URL", "\"${if (validConfig) testUrl else ""}\"")
        buildConfigField("String", "SUPABASE_PUBLIC_KEY", "\"${if (validConfig) testKey else ""}\"")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(project(":game"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
}
