import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val localKeystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val mupaPulseBaseUrl: String = (
    System.getenv("MUPA_PULSE_URL")
        ?: localProps.getProperty("mupa.pulse.url")
        ?: ""
).trim().trimEnd('/')

/** Kunci aplikasi Last.fm (last.fm/api/account/create). Tanpa kunci ini, menu Last.fm tidak ditampilkan. */
fun lastFmValue(env: String, property: String): String {
    val value = (System.getenv(env) ?: localProps.getProperty(property) ?: "").trim()
    if (value.isNotEmpty() && !value.matches(Regex("[0-9a-fA-F]{32}"))) throw GradleException("$env must be 32 hex characters")
    return value
}

android {
    namespace = "com.xeno.mupa"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.xeno.mupa"
        minSdk = 26
        targetSdk = 35
        versionCode = 148
        versionName = "8.7.0"
        buildConfigField("String", "MUPA_PULSE_BASE_URL", "\"$mupaPulseBaseUrl\"")
        buildConfigField("String", "LASTFM_API_KEY", "\"${lastFmValue("MUPA_LASTFM_API_KEY", "mupa.lastfm.key")}\"")
        buildConfigField("String", "LASTFM_API_SECRET", "\"${lastFmValue("MUPA_LASTFM_API_SECRET", "mupa.lastfm.secret")}\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        localeFilters += listOf("id", "en", "zh-rCN")
    }

    experimentalProperties["android.experimental.art-profile-r8-rewriting"] = true
    experimentalProperties["android.experimental.r8.dex-startup-optimization"] = true

    signingConfigs {
        create("release") {
            val envPath = System.getenv("MUPA_KEYSTORE_PATH")
                ?: localKeystoreProps.getProperty("storeFile")
            val customFile = envPath?.let { file(it) }?.takeIf { it.exists() }
            if (customFile != null) {
                storeFile = customFile
                storePassword = System.getenv("MUPA_KEYSTORE_PASSWORD")
                    ?: localKeystoreProps.getProperty("storePassword")
                keyAlias = System.getenv("MUPA_KEY_ALIAS")
                    ?: localKeystoreProps.getProperty("keyAlias")
                keyPassword = System.getenv("MUPA_KEY_PASSWORD")
                    ?: localKeystoreProps.getProperty("keyPassword")
            } else {
                val wantsRelease = gradle.startParameter.taskNames.any {
                    it.contains("Release", ignoreCase = true)
                }
                if (wantsRelease) {
                    throw GradleException(
                        "Release signing keystore not configured. Provide local gitignored keystore.properties " +
                            "or MUPA_KEYSTORE_PATH / MUPA_KEYSTORE_PASSWORD / MUPA_KEY_ALIAS / MUPA_KEY_PASSWORD env vars.",
                    )
                }
            }
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkDependencies = true
        // Perintah suara "putar lagu X di Mupa" belum didukung, jadi filternya sengaja tidak dipasang.
        disable += "MissingIntentFilterForMediaSearch"
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
            all {
                it.systemProperty(
                    "robolectric.dependency.repo.url",
                    "https://maven-central.storage-download.googleapis.com/maven2/",
                )
                it.systemProperty("robolectric.dependency.repo.id", "google-mirror")
                // Di CI, nama tes yang sedang berjalan dicatat supaya penjalan tes yang mati mendadak bisa dilacak.
                if (System.getenv("CI") != null) {
                    it.testLogging {
                        events("started", "failed")
                        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
                    }
                }
            }
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/INDEX.LIST"
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/*.version"
            excludes += "META-INF/proguard/*"
            excludes += "DebugProbesKt.bin"
            excludes += "kotlin-tooling-metadata.json"
            excludes += "kotlin/**"
            excludes += "google/protobuf/**"
            excludes += "core/java_features_proto-*"
            excludes += "org/mozilla/javascript/resources/Messages_zh_CN.properties"
            excludes += "org/mozilla/javascript/resources/Messages_fr.properties"
        }
    }
}

composeCompiler {
    stabilityConfigurationFiles.add(
        rootProject.layout.projectDirectory.file("compose_compiler_config.conf"),
    )
    val isReleaseTask = gradle.startParameter.taskNames.any {
        it.contains("Release", ignoreCase = true)
    }
    includeSourceInformation.set(!isReleaseTask)
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:domain"))
    implementation(project(":core:designsystem"))
    implementation(project(":streaming:api"))
    implementation(project(":streaming:innertube"))
    implementation(project(":streaming:jiosaavn"))
    implementation(project(":streaming:aggregator"))
    implementation(project(":playback"))
    implementation(project(":engine:local"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.session)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.zxing.core)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    // Hilt membawa pembaca metadata untuk Kotlin 2.4; versinya harus mengikuti Kotlin yang dipakai.
    ksp(libs.kotlin.metadata.jvm)

    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(testFixtures(project(":streaming:api")))
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
}
