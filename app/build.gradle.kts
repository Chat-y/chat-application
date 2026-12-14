import java.io.ByteArrayInputStream
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.GZIPInputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("androidx.baselineprofile")
}

// google-services.json is per-environment and not committed; without it the
// plugin must not run or the build fails. FCM code compiles regardless and
// stays inert until the file (and a build) exists.
if (file("google-services.json").isFile) {
    apply(plugin = "com.google.gms.google-services")
}

// Push: content-free FCM data nudges (approved 2026-11-07) wake the app to
// fetch+decrypt over the authenticated channel; the websocket carries
// everything while the app is open. Requires google-services.json (not in
// the repo) at app/ for release builds.

// Only public client routing keys are read. Never embed credentials in these values.
val routingKeys = setOf("REST_API_BASE_URL", "TENANT_ID", "WEBSOCKET_URL")
val routingDotenv = rootProject.file(".env").takeIf { it.isFile }?.readLines()?.mapNotNull { line ->
    val clean = line.trim().removePrefix("export ")
    if (clean.startsWith("#") || !clean.contains("=")) null else {
        val key = clean.substringBefore("=").trim()
        var value = clean.substringAfter("=").trim()
        if (value.length >= 2 && ((value.first() == '\"' && value.last() == '\"') ||
                    (value.first() == '\'' && value.last() == '\''))) value = value.substring(1, value.length - 1)
        if (key in routingKeys) key to value else null
    }
}?.toMap().orEmpty()
fun javaString(value: String): String = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\""

// ── App version: the repo-root VERSION file is the single source of truth.
// Nothing else hard-codes the version. A missing or malformed VERSION fails the
// build instead of shipping a default that a store would reject.
val chatyVersionFile = rootProject.file("VERSION")
val chatySemver: String = run {
    check(chatyVersionFile.isFile) {
        "VERSION is missing at ${chatyVersionFile.path}. The repo-root VERSION file is the only source of the app version."
    }
    val raw = chatyVersionFile.readText().trim()
    check(Regex("^\\d+\\.\\d+\\.\\d+$").matches(raw)) {
        "VERSION must be MAJOR.MINOR.PATCH, for example 1.6.0 (found \"$raw\")."
    }
    raw
}
val chatyVersionParts = chatySemver.split(".").map { it.toInt() }
// Reproducible and increasing: 1.6.0 -> 10600. Play requires a versionCode that
// never goes backwards, and it has to come from the same file as the name or the
// two drift apart again.
val chatyDerivedVersionCode =
    chatyVersionParts[0] * 10000 + chatyVersionParts[1] * 100 + chatyVersionParts[2]
// Overrides exist for a one-off build only. Absent means the value comes from VERSION.
val chatyVersionCodeOverride = providers.gradleProperty("chatyVersionCode")
    .orElse(providers.environmentVariable("CHATY_VERSION_CODE"))
    .orNull?.trim()?.takeIf { it.isNotEmpty() }
val chatyVersionCode = if (chatyVersionCodeOverride != null) {
    requireNotNull(chatyVersionCodeOverride.toIntOrNull()) {
        "chatyVersionCode must be an integer (found \"$chatyVersionCodeOverride\")."
    }
} else {
    chatyDerivedVersionCode
}
val chatyVersionName = providers.gradleProperty("chatyVersionName")
    .orElse(providers.environmentVariable("CHATY_VERSION_NAME"))
    .orNull?.trim()?.takeIf { it.isNotEmpty() } ?: chatySemver

// ── Release signing identity. Fail closed: there is no generated, debug or
// "temporary" fallback for a release build. CI materializes the keystore from
// the CHATY_KEYSTORE_B64 secret into ci/keystore/chaty-release.jks (gitignored,
// *.jks); the offline backup lives with the user. verifyReleaseSigning below
// checks the identity before R8 runs.
val chatyKeyAlias = "chaty"
val chatyKeystoreFile = rootProject.file(
    providers.gradleProperty("CHATY_KEYSTORE_PATH")
        .orElse(providers.environmentVariable("CHATY_KEYSTORE_PATH"))
        .orElse("ci/keystore/chaty-release.jks")
        .get()
)
val chatyKeystorePassword = providers.gradleProperty("CHATY_KEYSTORE_PASSWORD")
    .orElse(providers.environmentVariable("CHATY_KEYSTORE_PASSWORD"))
    .orNull.orEmpty()
// Optional pin: the SHA-256 of the release certificate, hex, colons allowed.
// When set, any other key (regenerated, or a throwaway) fails the build.
val chatyExpectedCertSha256 = providers.gradleProperty("CHATY_CERT_SHA256")
    .orElse(providers.environmentVariable("CHATY_CERT_SHA256"))
    .orNull.orEmpty()

// Defined before android {} so sourceSets can swap the stub when native MLS is skipped.
val skipMlsNative = providers.gradleProperty("skipMlsNative").orElse("false").map { it == "true" }
val splitApks = providers.gradleProperty("splitApks").orElse("false").map { it == "true" }

android {
    namespace = "com.example.chat"
    compileSdk = 36

    splits {
        abi {
            isEnable = splitApks.get()
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }

    defaultConfig {
        applicationId = "com.logybyte.chaty"
        minSdk = 24
        targetSdk = 36
        versionCode = chatyVersionCode
        versionName = chatyVersionName
        routingKeys.forEach { key ->
            buildConfigField("String", key, javaString(providers.gradleProperty(key).orElse(providers.environmentVariable(key)).orNull.orEmpty()))
            buildConfigField("String", "DOTENV_" + key, javaString(routingDotenv[key].orEmpty()))
        }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Dart String.fromEnvironment('CHATY_PLAY_STORE_URL', defaultValue: ...): override with
        // -PCHATY_PLAY_STORE_URL=... or the CHATY_PLAY_STORE_URL environment variable at build time.
        val playStoreUrl = providers.gradleProperty("CHATY_PLAY_STORE_URL")
            .orElse(providers.environmentVariable("CHATY_PLAY_STORE_URL"))
            .orElse("https://play.google.com/store/apps/details?id=com.logybyte.chaty")
            .get()
        buildConfigField("String", "CHATY_PLAY_STORE_URL", "\"" + playStoreUrl.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
        // Tamper guard (patch 26): expected release signing-cert SHA-256 plus
        // the enforcement switch. Empty hash = signature check skipped; both
        // default off so local/dev builds are unaffected. The real hash lives
        // with the keystore owner (CI/vault), never in the repo.
        buildConfigField("String", "CHATY_CERT_SHA256", javaString(chatyExpectedCertSha256))
        val tamperEnforce = providers.gradleProperty("CHATY_TAMPER_ENFORCE")
            .orElse(providers.environmentVariable("CHATY_TAMPER_ENFORCE")).orNull
            ?.equals("true", ignoreCase = true) ?: false
        buildConfigField("boolean", "CHATY_TAMPER_ENFORCE", tamperEnforce.toString())
    }

    signingConfigs {
        create("chaty") {
            // Stable release identity for com.logybyte.chaty (user-directed 2026-10-29).
            // Fail closed: an absent keystore, an empty password or a certificate that
            // is not the expected one fails verifyReleaseSigning before R8 runs - never
            // an ephemeral fallback and never an unsigned release APK.
            storeFile = chatyKeystoreFile
            keyAlias = chatyKeyAlias
            storePassword = chatyKeystorePassword
            keyPassword = chatyKeystorePassword
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs["chaty"]
        }
        debug {
            isMinifyEnabled = false
            // Share the stable Chaty identity so debug/release installs can update in place when available.
            // Debug alone may fall back to the debug key: it is not a distributable build.
            if (chatyKeystoreFile.exists()) {
                signingConfig = signingConfigs["chaty"]
            }
        }
    }

    testOptions {
        // Emulator UI tests: system animations off to cut flake in the shard runs.
        animationsDisabled = true
        // Local unit tests run against the android.jar stubs, where every android.util.Log call
        // throws "Method e in android.util.Log not mocked". The call service logs its failure
        // path, so a test that exercises a failed call died with that RuntimeException instead
        // of the exception it was asserting on. Returning defaults makes the stubs no-ops.
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        jniLibs {
            // Compress native .so libraries inside the APK so split APKs stay under Telegram's 50 MB limit.
            useLegacyPackaging = true
            // Android loads the UniFFI shim, which links the Rust OpenMLS API into itself.
            // Do not ship the independent Flutter/FRB cdylib. Keep libchaty_mls_native.so.
            // Source + historical arm64 ELF audited; final split APK/runtime validation is still required.
            excludes += "**/libopenmls_frb.so"
        }
        resources {
            // bcprov-jdk18on (Ed25519 device keys) and jspecify both ship this
            // multi-release-jar metadata; keep first, drop duplicates.
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        }
    }

    sourceSets {
        getByName("main") {
            if (skipMlsNative.get()) {
                java.srcDir("src/uniffiStub/java")
            } else {
                java.srcDir(layout.buildDirectory.dir("generated/uniffi"))
                jniLibs.srcDir(layout.buildDirectory.dir("jniLibs"))
            }
            assets.srcDir(layout.buildDirectory.dir("generated/faceModel/assets"))
            assets.srcDir(layout.buildDirectory.dir("generated/selfieModel/assets"))
            res.srcDir(layout.buildDirectory.dir("generated/launcherIcons/res"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// ── Release signing guard, before R8 spends the build.
// AGP only reports a bad keystore deep inside assembleRelease, and nothing checks
// that the keystore really is the Chaty identity. This runs first and names the
// problem. It covers assembleRelease and bundleRelease, the two distributable paths.
val verifyReleaseSigning = tasks.register("verifyReleaseSigning") {
    group = "verification"
    description =
        "Fails a release build when the release signing identity is missing, unreadable, or not the expected certificate."
    doLast {
        check(chatyKeystoreFile.isFile) {
            "Release signing identity missing: ${chatyKeystoreFile.path} does not exist. " +
                "CI writes it from the CHATY_KEYSTORE_B64 secret; locally, set CHATY_KEYSTORE_PATH to your copy of the Chaty release keystore. " +
                "A release build is never signed with a generated or debug key."
        }
        check(chatyKeystorePassword.isNotEmpty()) {
            "Release signing identity incomplete: CHATY_KEYSTORE_PASSWORD (or -PCHATY_KEYSTORE_PASSWORD) is empty, " +
                "so ${chatyKeystoreFile.path} cannot be opened."
        }
        // The retired CI fallback generated a throwaway keystore with this exact
        // password. Refusing it here means that fallback can never produce a
        // distributable build again, even if the workflow is left untouched.
        check(!chatyKeystorePassword.equals("android", ignoreCase = true)) {
            "Release signing identity is a throwaway: the keystore password is the placeholder the old CI fallback used. " +
                "Set CHATY_KEYSTORE_B64 / CHATY_KEYSTORE_PASSWORD to the real Chaty release keystore and its password."
        }
        var keyStore: java.security.KeyStore? = null
        var lastError: Throwable? = null
        for (type in listOf("PKCS12", "JKS")) {
            try {
                val candidate = java.security.KeyStore.getInstance(type)
                chatyKeystoreFile.inputStream().use { candidate.load(it, chatyKeystorePassword.toCharArray()) }
                keyStore = candidate
                break
            } catch (t: Throwable) {
                lastError = t
            }
        }
        val store = keyStore ?: throw GradleException(
            "Release signing identity unreadable: ${chatyKeystoreFile.path} opened neither as PKCS12 nor as JKS. " +
                "Check CHATY_KEYSTORE_PASSWORD. Last error: ${lastError?.message}"
        )
        check(store.containsAlias(chatyKeyAlias)) {
            "Release signing identity wrong: ${chatyKeystoreFile.path} has no '$chatyKeyAlias' alias " +
                "(aliases: ${store.aliases().toList().joinToString()})."
        }
        val certificate = store.getCertificate(chatyKeyAlias) as? java.security.cert.X509Certificate
            ?: throw GradleException(
                "Release signing identity wrong: alias '$chatyKeyAlias' in ${chatyKeystoreFile.path} is not an X.509 certificate."
            )
        val sha256 = MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
            .joinToString("") { "%02x".format(it) }
        if (chatyExpectedCertSha256.isNotBlank()) {
            val expected = chatyExpectedCertSha256.lowercase().replace(":", "").trim()
            check(sha256 == expected) {
                "Release signing identity mismatch: the certificate for '$chatyKeyAlias' is SHA-256 $sha256, " +
                    "but CHATY_CERT_SHA256 says $expected. This is not the Chaty release key, so the build could not " +
                    "update an installed Chaty. Refusing to sign."
            }
        }
        logger.lifecycle("Release signing identity verified: alias '$chatyKeyAlias', certificate SHA-256 $sha256")
    }
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(verifyReleaseSigning) }

dependencies {
    // Optional SIM-number chooser; no phone/SMS permission and no ownership assertion.
    implementation("com.google.android.gms:play-services-auth:21.2.0")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    // Local bundled GeoLibre map: origin-scoped WebMessageListener and assets loader.
    implementation("androidx.webkit:webkit:1.18.0")
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    // App-lock biometric / device-credential adapter (Dart local_auth). fragment is pinned above biometric's
    // transitive 1.2.5 so it matches activity 1.9.x.
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment:1.8.9")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    // P-08 (performance audit): collectAsStateWithLifecycle, so flows stop collecting while
    // the screen is stopped instead of keeping the app awake in the background.
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    // P-10 (performance audit): installs the baseline profile on every API level the app
    // supports, including the library-provided Compose, Coil and OkHttp rules, instead of
    // relying on the platform consuming it only where ART happens to.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    // Material 3 HCT palette from a seed color, used by the Dynamic Island engine
    // for its accent-color themes.
    implementation("com.materialkolor:material-kolor:2.0.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    // Apache-2.0, same Coil version: scoped animated WebP sticker decoder, no extra network route.
    implementation("io.coil-kt:coil-gif:2.7.0")
    // Lottie (Apache-2.0) for the animated-emoji Noto JSON fallback (Dart animated_emoji streams Noto Lottie).
    implementation("com.airbnb.android:lottie-compose:6.7.1")
    // QR render + scanner (linked devices): zxing core + CameraX + ML Kit
    // barcode (same decode engine mobile_scanner uses on Android). All free,
    // on-device. Availability verified 200 on Maven Central / Google Maven.
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.camera:camera-camera2:1.6.2")
    implementation("androidx.camera:camera-core:1.6.2")
    implementation("androidx.camera:camera-extensions:1.6.2")
    implementation("androidx.camera:camera-lifecycle:1.6.2")
    implementation("androidx.camera:camera-view:1.6.2")
    implementation("androidx.camera:camera-video:1.6.2")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.security:security-crypto:1.1.0-alpha07")
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1") // Ed25519 device-key signing (DeviceIdentityManager)
    implementation("androidx.exifinterface:exifinterface:1.3.7") // orientation bake + EXIF strip (media tiers)
    // Room + SQLCipher: encrypted local message DB (matrices 11/18). The
    // passphrase lives in SecureKeyValueStore; never in prefs or code.
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("net.zetetic:sqlcipher-android:4.6.1")
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Required by the uniffi-generated Kotlin bindings (JNA native calls).
    implementation("net.java.dev.jna:jna:5.14.0@aar")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("io.github.webrtc-sdk:android:150.7871.04")
    implementation("androidx.media3:media3-exoplayer:1.8.0")
    implementation("androidx.media3:media3-ui:1.8.0")
    implementation("com.google.mediapipe:tasks-vision:1.1.1")
    debugImplementation("androidx.compose.ui:ui-tooling")

    androidTestImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    // org.json so unit tests exercise the same JSON helpers as the device.
    testImplementation("org.json:json:20241224")

    // Baseline Profile generator module (final-list item 23).
    "baselineProfile"(project(":baselineprofile"))
}

// ── MLS native binding (mls-native UniFFI shim over the repo-owned OpenMLS
// Rust crate in third_party/openmls_android/rust). Requires cargo-ndk and the
// Android NDK; the CI workflow installs both. Local builds without Rust can
// skip with -PskipMlsNative (the app then fails closed at runtime, by design).
val mlsJniLibsDir = layout.buildDirectory.dir("jniLibs")
val uniffiOutDir = layout.buildDirectory.dir("generated/uniffi")

val buildMlsNative = tasks.register<Exec>("buildMlsNative") {
    onlyIf { !skipMlsNative.get() }
    // cargo-ndk resolves the crate from the working directory, so run inside
    // mls-native rather than passing --manifest-path from the repo root.
    workingDir = rootProject.file("mls-native")
    commandLine(
        "cargo", "ndk",
        "-t", "arm64-v8a", "-t", "armeabi-v7a", "-t", "x86_64",
        "-o", mlsJniLibsDir.get().asFile.absolutePath,
        "build", "--release",
    )
}

val generateUniffiBindings = tasks.register<Exec>("generateUniffiBindings") {
    onlyIf { !skipMlsNative.get() }
    dependsOn(buildMlsNative)
    workingDir = rootProject.file("mls-native")
    commandLine(
        "cargo", "run", "--release",
        "--features", "uniffi/cli", "--bin", "uniffi-bindgen", "generate",
        "--library", mlsJniLibsDir.get().file("arm64-v8a/libchaty_mls_native.so").asFile.absolutePath,
        "--language", "kotlin",
        "--out-dir", uniffiOutDir.get().asFile.absolutePath,
    )
}

tasks.named("preBuild") { dependsOn(generateUniffiBindings) }


// ── MediaPipe face landmarker model (FaceDetectionBridge.MODEL_ASSET).
// Downloaded at build time from the official MediaPipe model bucket and
// verified against the pinned SHA-256 (fail closed on mismatch), so no
// binary lives in the repo and the app carries no runtime network
// dependency for the model.
val faceLandmarkerUrl =
    "https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task"
val faceLandmarkerSha256 =
    "64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff"
val faceLandmarkerSize = 3758596L
val faceLandmarkerAssetsDir = layout.buildDirectory.dir("generated/faceModel/assets")

val downloadFaceLandmarker = tasks.register("downloadFaceLandmarker") {
    val outFile = faceLandmarkerAssetsDir.get().file("face_landmarker.task").asFile
    outputs.file(outFile)
    doLast {
        fun sha256(f: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
        if (outFile.exists() && outFile.length() == faceLandmarkerSize &&
            sha256(outFile) == faceLandmarkerSha256
        ) {
            return@doLast
        }
        outFile.parentFile.mkdirs()
        val tmp = File(outFile.parentFile, outFile.name + ".download")
        tmp.delete()
        URI(faceLandmarkerUrl).toURL().openStream().use { input ->
            tmp.outputStream().use { input.copyTo(it) }
        }
        check(tmp.length() == faceLandmarkerSize) {
            tmp.delete()
            "face_landmarker.task size mismatch: got ${tmp.length()}, want $faceLandmarkerSize"
        }
        val hash = sha256(tmp)
        check(hash == faceLandmarkerSha256) {
            tmp.delete()
            "face_landmarker.task SHA-256 mismatch: got $hash, want $faceLandmarkerSha256"
        }
        check(tmp.renameTo(outFile)) { "failed to move $tmp to $outFile" }
    }
}

tasks.named("preBuild") { dependsOn(downloadFaceLandmarker) }

// Selfie segmentation model for the bg_* camera effects: downloaded from the
// canonical MediaPipe model bucket at build time and verified against the
// pinned SHA-256 (fail closed on mismatch). Same contract as face_landmarker:
// no binary in the repo, no runtime network dependency. License: Apache 2.0
// (MediaPipe model card, storage.googleapis.com/mediapipe-models).
val selfieSegmenterUrl =
    "https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_segmenter/float16/1/selfie_segmenter.tflite"
val selfieSegmenterSha256 =
    "191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b"
val selfieSegmenterSize = 249537L
val selfieSegmenterAssetsDir = layout.buildDirectory.dir("generated/selfieModel/assets")

val downloadSelfieSegmenter = tasks.register("downloadSelfieSegmenter") {
    val outFile = selfieSegmenterAssetsDir.get().file("selfie_segmenter.tflite").asFile
    outputs.file(outFile)
    doLast {
        fun sha256(f: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
        if (outFile.exists() && outFile.length() == selfieSegmenterSize &&
            sha256(outFile) == selfieSegmenterSha256
        ) {
            return@doLast
        }
        outFile.parentFile.mkdirs()
        val tmp = File(outFile.parentFile, outFile.name + ".download")
        tmp.delete()
        URI(selfieSegmenterUrl).toURL().openStream().use { input ->
            tmp.outputStream().use { input.copyTo(it) }
        }
        check(tmp.length() == selfieSegmenterSize) {
            tmp.delete()
            "selfie_segmenter.tflite size mismatch: got ${tmp.length()}, want $selfieSegmenterSize"
        }
        val hash = sha256(tmp)
        check(hash == selfieSegmenterSha256) {
            tmp.delete()
            "selfie_segmenter.tflite SHA-256 mismatch: got $hash, want $selfieSegmenterSha256"
        }
        check(tmp.renameTo(outFile)) { "failed to move $tmp to $outFile" }
    }
}

tasks.named("preBuild") { dependsOn(downloadSelfieSegmenter) }


// Launcher alias icons (warm/outline/obsidian/glass/signal/fold x 5 densities). The PNGs are stored
// as a base64 tar.gz (split into part-NN.b64 files) of drawable-<density>/ic_launcher_<variant>.png because binary files cannot be
// committed through the integration route; this task unpacks them into a generated res dir.
val launcherIconsParts = layout.projectDirectory.dir("launcher-icons")
val launcherIconsArchiveSha256 = "2a74ea89718b259492671201be7ffabdfc8aa8a735d5d0949bdb0c08b3ee3f99"
val launcherIconsOutDir = layout.buildDirectory.dir("generated/launcherIcons/res")

val unpackLauncherIcons = tasks.register("unpackLauncherIcons") {
    inputs.dir(launcherIconsParts)
    outputs.dir(launcherIconsOutDir)
    doLast {
        val out = launcherIconsOutDir.get().asFile
        out.deleteRecursively()
        out.mkdirs()
        val parts = launcherIconsParts.asFile.listFiles { f -> f.name.startsWith("part-") && f.name.endsWith(".b64") }!!.sortedBy { it.name }
        check(parts.isNotEmpty()) { "no launcher icon archive parts" }
        val raw = Base64.getMimeDecoder().decode(parts.joinToString("") { it.readText().trim() })
        val archiveSha256 = MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { "%02x".format(it) }
        check(archiveSha256 == launcherIconsArchiveSha256) {
            "launcher icon archive SHA-256 mismatch: got $archiveSha256, want $launcherIconsArchiveSha256"
        }
        val allowedIcon = Regex("^drawable-(mdpi|hdpi|xhdpi|xxhdpi|xxxhdpi)/ic_launcher_(warm|outline|obsidian|glass|signal|fold)\\.png$")
        GZIPInputStream(ByteArrayInputStream(raw)).use { gz ->
            val header = ByteArray(512)
            fun readFully(buf: ByteArray, len: Int): Boolean {
                var n = 0
                while (n < len) {
                    val r = gz.read(buf, n, len - n)
                    if (r < 0) return false
                    n += r
                }
                return true
            }
            while (readFully(header, 512)) {
                if (header.all { it == 0.toByte() }) break
                val name = String(header, 0, 100, Charsets.US_ASCII).trimEnd(0.toChar())
                val size = String(header, 124, 12, Charsets.US_ASCII).trim(0.toChar(), ' ').toLong(8)
                val type = header[156].toInt().toChar()
                val padded = ((size + 511) / 512) * 512
                val data = ByteArray(padded.toInt())
                if (padded > 0) check(readFully(data, padded.toInt())) { "truncated tar entry $name" }
                if ((type == '0' || type == 0.toChar()) && size > 0) {
                    val clean = name.removePrefix("./")
                    check(allowedIcon.matches(clean)) { "unexpected tar entry $clean" }
                    val target = File(out, clean)
                    target.parentFile.mkdirs()
                    target.writeBytes(data.copyOf(size.toInt()))
                }
            }
        }
        val count = out.walkTopDown().count { it.isFile && it.name.startsWith("ic_launcher_") }
        check(count == 30) { "expected 30 launcher icons, unpacked $count" }
    }
}

tasks.named("preBuild") { dependsOn(unpackLauncherIcons) }
