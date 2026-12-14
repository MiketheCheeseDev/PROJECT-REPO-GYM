plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.ironlog.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ironlog.app"
        minSdk = 26
        targetSdk = 36
        // CI passes the run number so every build installs as an update.
        versionCode = (System.getenv("IRONLOG_VERSION_CODE") ?: "1").toInt()
        versionName = "1.0.${System.getenv("IRONLOG_VERSION_CODE") ?: "0"}"
    }

    // Release builds must always be signed with the same key, or a new APK will not install over
    // the old one. The repo is public, so the key never lives here: it comes from the environment
    // (GitHub Actions secrets in CI, a local file on your machine). Without it, release falls back
    // to the debug key, which is fine for trying a build but not for your phone.
    val releaseKeystore = System.getenv("IRONLOG_KEYSTORE_FILE")?.let(::file)?.takeIf { it.isFile }
    val releasePassword = System.getenv("IRONLOG_KEYSTORE_PASSWORD")?.takeIf { it.isNotEmpty() }
    signingConfigs {
        if (releaseKeystore != null && releasePassword != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = releasePassword
                keyAlias = "ironlog"
                keyPassword = releasePassword
            }
        }
    }

    buildTypes {
        debug {
            // Installs next to the real app instead of clashing with it.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // No shrinking: the APK is only for one phone, and an R8 mistake would only show up
            // there as a crash, since there is no device in CI to catch it.
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
            // Screenshot tour runs only with -Pscreenshots, and writes to app/build/screenshots.
            it.systemProperty("ironlog.screenshots", (project.findProperty("screenshots") != null).toString())
            it.systemProperty("ironlog.screenshotDir", layout.buildDirectory.dir("screenshots").get().asFile.absolutePath)
            it.maxHeapSize = "3g"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
