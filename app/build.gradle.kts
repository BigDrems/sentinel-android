import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.jar.JarFile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// ---------------------------------------------------------------------------------------------
// Release signing (LT8 Milestone 5). The upload keystore and its exported certificate sit in
// android/app/ (git-ignored). The passwords are never in this repository: they are read from a
// private file outside every repository, whose path is in the user environment variable
// BIOMAP_SIGNING_PROPERTIES (or -Pbiomap.signing.file=<path>). The file holds plain lines:
//   storePassword=<keystore password>
//   keyPassword=<key password; leave empty to use the keystore password (PKCS12)>
// Debug builds, tests and lint never read it. See sentinel-specs/planning/android-lt8-milestone-5-record.md.
// ---------------------------------------------------------------------------------------------
val releaseKeystore: File = rootProject.file("android/app/release-key.p12")
val uploadCertificate: File = rootProject.file("android/app/upload_certificate.pem")
val releaseKeyAlias = "release"

/** Only builds that package a release read the secrets; every other build (tests, lint, debug) leaves them alone. */
val releasePackagingRequested: Boolean = gradle.startParameter.taskNames.any { requested ->
    requested.substringAfterLast(':') in
        setOf("bundleRelease", "assembleRelease", "packageRelease", "signReleaseBundle", "installRelease", "build", "assemble", "bundle")
}

/** `key=value` lines, read literally (no escapes), so any password character works. */
fun readPlainSettings(file: File): Map<String, String> =
    file.readText(Charsets.UTF_8).removePrefix("\uFEFF").lineSequence()
        .map { it.trimEnd('\r') }
        .filter { it.isNotBlank() && !it.trimStart().startsWith("#") }
        .mapNotNull { line ->
            val at = line.indexOf('=')
            if (at <= 0) null else line.substring(0, at).trim() to line.substring(at + 1).trim()
        }
        .toMap()

class ReleaseSecrets(val storePassword: String, val keyPassword: String) {
    override fun toString() = "ReleaseSecrets(hidden)" // never printed
}

/** The secrets, or why they can't be used. Never includes a password in the message. */
val releaseSigning: Pair<ReleaseSecrets?, String?> = run {
    if (!releasePackagingRequested) return@run null to "To sign a release, run :app:bundleRelease or :app:assembleRelease."
    val setUp = "Release signing needs the private file described in app/build.gradle.kts " +
        "(see sentinel-specs/planning/android-lt8-milestone-5-record.md). Debug builds and tests don't."
    val path = providers.gradleProperty("biomap.signing.file")
        .orElse(providers.environmentVariable("BIOMAP_SIGNING_PROPERTIES")).orNull
    when {
        !releaseKeystore.isFile -> null to "Upload keystore not found at ${releaseKeystore.path}. $setUp"
        path.isNullOrBlank() -> null to "BIOMAP_SIGNING_PROPERTIES is not set (restart Android Studio or the terminal after setting it). $setUp"
        !File(path).isFile -> null to "The signing file named by BIOMAP_SIGNING_PROPERTIES does not exist: $path. $setUp"
        else -> {
            val settings = readPlainSettings(File(path))
            val storePassword = settings["storePassword"].orEmpty()
            val keyPassword = settings["keyPassword"].orEmpty().ifEmpty { storePassword }
            if (storePassword.isEmpty()) null to "storePassword is empty in $path. $setUp"
            else ReleaseSecrets(storePassword, keyPassword) to null
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Public sign-in settings (A1). They live in gradle.properties (biomap.*), not in Kotlin, and are
// copied into BuildConfig; config/AppConfig.kt is the only reader. They are public by design,
// but they are checked here so a typo or a pasted secret fails the build instead of shipping.
// ---------------------------------------------------------------------------------------------
fun publicSetting(name: String): String = providers.gradleProperty(name).orNull?.trim().orEmpty()

/** Refuses characters that would break the generated Java string or hide a second value. */
fun checkPlain(name: String, value: String) {
    if (value.any { it == '"' || it == '\\' || it.isWhitespace() || it.isISOControl() }) {
        throw GradleException("$name contains a quote, backslash, space or control character.")
    }
}

/** An https:// base URL without a trailing slash, or "" when [required] is false and it is unset. */
fun httpsBaseUrl(name: String, required: Boolean): String {
    val value = publicSetting(name).trimEnd('/')
    if (value.isEmpty()) {
        if (required) throw GradleException("$name is missing from gradle.properties.")
        return ""
    }
    checkPlain(name, value)
    if (!value.startsWith("https://") || value.length <= "https://".length) {
        throw GradleException("$name must be an https:// URL (cleartext http is blocked on the phone).")
    }
    return value
}

val supabaseUrl = httpsBaseUrl("biomap.supabaseUrl", required = true)
val supabasePublishableKey = publicSetting("biomap.supabasePublishableKey").also { key ->
    checkPlain("biomap.supabasePublishableKey", key)
    // A secret (service-role) key bypasses every database rule. It must never reach a phone.
    if (key.startsWith("sb_secret_") || key.contains("service_role")) {
        throw GradleException("biomap.supabasePublishableKey holds a SECRET key. Use the sb_publishable_ key; never ship a secret.")
    }
    if (!key.startsWith("sb_publishable_")) {
        throw GradleException("biomap.supabasePublishableKey must be the project's sb_publishable_ key.")
    }
}
val googleWebClientId = publicSetting("biomap.googleWebClientId").also { id ->
    checkPlain("biomap.googleWebClientId", id)
    if (!id.endsWith(".apps.googleusercontent.com")) {
        throw GradleException("biomap.googleWebClientId must be the Web OAuth client ID (…apps.googleusercontent.com).")
    }
}
// Blank = sign-in switched off (the button stays disabled), so these two are optional.
val apiBaseUrl = httpsBaseUrl("biomap.apiBaseUrl", required = false)
val webBaseUrl = httpsBaseUrl("biomap.webBaseUrl", required = false)

android {
    namespace = "com.makersphere.biomapleyte"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "com.makersphere.biomapleyte"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Public sign-in settings, checked above. Read only through config/AppConfig.kt.
        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"$supabasePublishableKey\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
        buildConfigField("String", "WEB_BASE_URL", "\"$webBaseUrl\"")
    }

    signingConfigs {
        create("release") {
            storeFile = releaseKeystore
            storeType = "pkcs12"
            keyAlias = releaseKeyAlias
            releaseSigning.first?.let { secrets ->
                storePassword = secrets.storePassword
                keyPassword = secrets.keyPassword
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
                // Extra R8 rules are in src/main/keepRules/*.keep; each file says why it exists.
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        // Off by default in AGP 9; carries the public sign-in settings above.
        buildConfig = true
    }
    testOptions {
        // Robolectric needs the merged manifest to open the empty activity Compose UI tests draw in.
        unitTests.isIncludeAndroidResources = true
    }
}

// Stops a release package early, with a clear message, when the signing secrets are missing.
// Marked incompatible with the configuration cache, so Gradle stores nothing from a release
// build (the cache would otherwise hold the signing passwords).
val checkReleaseSigning = tasks.register("checkReleaseSigning") {
    group = "release"
    description = "Fails with a clear message when the release signing secrets are missing."
    val problem = releaseSigning.second
    notCompatibleWithConfigurationCache("Release signing reads private passwords; nothing from it may be cached.")
    doLast {
        if (problem != null) throw GradleException(problem)
        logger.lifecycle("Release signing: keystore ${releaseKeystore.name}, alias $releaseKeyAlias, secrets found (not shown).")
    }
}

// Checks that the AAB is signed with the upload key, by comparing its signer certificate with
// the exported certificate android/app/upload_certificate.pem.
val verifyReleaseSignature = tasks.register("verifyReleaseSignature") {
    group = "release"
    description = "Fails unless app-release.aab is signed with the certificate in android/app/upload_certificate.pem."
    val bundle = layout.buildDirectory.file("outputs/bundle/release/app-release.aab")
    val certificateFile = uploadCertificate
    notCompatibleWithConfigurationCache("Part of the release signing build.")
    doLast {
        fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(":") { "%02X".format(it) }
        val expected = certificateFile.inputStream().use {
            CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate
        }
        val signers = mutableSetOf<String>()
        var unsigned = 0
        JarFile(bundle.get().asFile, true).use { jar ->
            for (entry in jar.entries().asSequence().filter { !it.isDirectory && !it.name.startsWith("META-INF/") }) {
                jar.getInputStream(entry).use { it.readBytes() } // reading checks the signature
                val certificates = entry.codeSigners?.map { it.signerCertPath.certificates.first() }.orEmpty()
                if (certificates.isEmpty()) unsigned++
                certificates.forEach { signers += sha256(it.encoded) }
            }
        }
        val want = sha256(expected.encoded)
        if (unsigned > 0 || signers != setOf(want)) {
            throw GradleException("app-release.aab is not signed with upload_certificate.pem only (unsigned entries: $unsigned, signers: $signers, expected: $want).")
        }
        logger.lifecycle("app-release.aab is signed with upload_certificate.pem (SHA-256 $want).")
    }
}

tasks.matching { it.name == "signReleaseBundle" || it.name == "packageRelease" }.configureEach { dependsOn(checkReleaseSigning) }
tasks.matching { it.name == "preReleaseBuild" && releasePackagingRequested }.configureEach { dependsOn(checkReleaseSigning) }
tasks.matching { it.name == "bundleRelease" }.configureEach { finalizedBy(verifyReleaseSignature) }

// Room writes a description of each database version here. Commit it: migrations need it later.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.compose)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    // Sign in with Google (A1): Credential Manager shows Google's account popup and returns an ID token.
    // play-services-auth is the Google provider on Android 8–13; googleid holds the Google option and credential.
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    // Reads photo rotation (EXIF) the same way on every Android version; see PhotoDecoding.kt.
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    // collectAsStateWithLifecycle in the screens; declared so it does not depend on another library pulling it in.
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.play.services.location)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    // Compose UI tests that run on the computer through Robolectric (no phone needed).
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}