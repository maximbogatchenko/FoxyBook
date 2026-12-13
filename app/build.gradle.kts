plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.kapt")
}

val localProps = run {
    val props = HashMap<String, String>()
    val f = file("${rootProject.projectDir}/local.properties")
    if (f.exists()) {
        f.readLines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                val eq = trimmed.indexOf('=')
                if (eq > 0) {
                    props[trimmed.substring(0, eq).trim()] = trimmed.substring(eq + 1).trim()
                }
            }
        }
    }
    props
}

android {
    namespace = "com.foxybook.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.foxybook.app"
        minSdk = 28
        targetSdk = 36
        versionCode = 12
        versionName = "2.0"

        // ARM для реальных устройств + x86_64 для эмуляторов.
        // В AAB попадают только нужные ABI благодаря abi split ниже.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("${rootProject.projectDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            val storeFilePath = localProps["RELEASE_STORE_FILE"]
            val storePasswordValue = localProps["RELEASE_STORE_PASSWORD"]
            val keyAliasValue = localProps["RELEASE_KEY_ALIAS"]
            val keyPasswordValue = localProps["RELEASE_KEY_PASSWORD"]

            // Молча собирать релиз с пустыми учётными данными опаснее, чем упасть:
            // ключи берём из local.properties или переменных окружения.
            if (listOf(storeFilePath, storePasswordValue, keyAliasValue, keyPasswordValue).any { it.isNullOrBlank() }) {
                throw GradleException(
                    "Отсутствуют данные подписи релиза. Задайте RELEASE_STORE_FILE, " +
                        "RELEASE_STORE_PASSWORD, RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD " +
                        "в local.properties или через -P/переменные окружения."
                )
            }

            storeFile = file("${rootProject.projectDir}/$storeFilePath")
            storePassword = storePasswordValue
            keyAlias = keyAliasValue
            keyPassword = keyPasswordValue
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
    }

    // Bundle: density + ABI split for AAB
    bundle {
        density {
            enableSplit = true
        }
        abi {
            enableSplit = true
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/license.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/notice.txt",
                "META-INF/ASL2.0",
                "META-INF/*.kotlin_module",
                "META-INF/INDEX.LIST",
                "kotlin/**",
                "/*.properties",
                "fabric/*.properties",
                "kotlin-tooling-metadata.json"
            )
        }
    }

    lint {
        // Линт должен ломать сборку, иначе ошибки копятся незаметно.
        abortOnError = true
        warningsAsErrors = false
        checkDependencies = false
    }
}

dependencies {
    // Compose BOM
    implementation(platform("androidx.compose:compose-bom:2026.01.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")

    // Activity + Lifecycle
    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.9.7")

    // Core
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")

    // Coil (image loading)
    implementation("io.coil-kt.coil3:coil-compose:3.3.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.3.0")

    // Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")

    // DataStore
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // DocumentFile for Storage Access Framework
    implementation("androidx.documentfile:documentfile:1.0.1")

    // Jsoup (FB2/EPUB parsing)
    implementation("org.jsoup:jsoup:1.21.1")

    // OkHttp (network)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // Koin DI
    implementation("io.insert-koin:koin-android:4.1.0")
    implementation("io.insert-koin:koin-androidx-compose:4.1.0")
    implementation("io.insert-koin:koin-compose:4.1.0")

    // Media3 for MediaSession/Notification
    implementation("androidx.media3:media3-session:1.5.1")
    implementation("androidx.media3:media3-common:1.5.1")

    // Room
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    kapt("androidx.room:room-compiler:2.8.4")

    debugImplementation("androidx.compose.ui:ui-tooling")

    // ─── Tests ───
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("org.jsoup:jsoup:1.21.1")
    testImplementation("org.json:json:20250107")
    testImplementation("io.mockk:mockk:1.13.14")
    // Конкретная реализация XmlPullParser для JVM-тестов: android.util.Xml
    // в unit-тестах нерабочий, а парсер OPDS/FB2 завязан на него.
    testImplementation("net.sf.kxml:kxml2:2.3.0")
}
