plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// The Android runtime Robolectric runs the tests on, fetched by Gradle (cached, retried) and handed
// to Robolectric in offline mode. Robolectric's own downloader failed on GitHub's runners.
val robolectricSdk: Configuration by configurations.creating { isTransitive = false }
val robolectricJars = layout.buildDirectory.dir("robolectric-jars")
val copyRobolectricJars = tasks.register<Sync>("copyRobolectricJars") {
    from(robolectricSdk)
    into(robolectricJars)
}

android {
    namespace = "com.ironlog.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ironlog.app"
        minSdk = 26
        targetSdk = 36
        // CI passes the run number as the code, so every build installs as an update, and the
        // release tag as the name (tag v0.1.0-beta gives 0.1.0-beta). Other builds are "dev.<code>".
        val code = System.getenv("IRONLOG_VERSION_CODE")?.toIntOrNull() ?: 1
        versionCode = code
        versionName = System.getenv("IRONLOG_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "dev.$code"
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

    // The exported Room schemas, so the migration test can build a version 1 database. Debug only:
    // Robolectric reads the debug assets, and release builds stay without them.
    sourceSets.getByName("debug").assets.srcDir("$projectDir/schemas")

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
            it.dependsOn(copyRobolectricJars)
            it.systemProperty("robolectric.offline", "true")
            it.systemProperty("robolectric.dependency.dir", robolectricJars.get().asFile.absolutePath)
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
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.health.connect)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.exifinterface)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.glance.appwidget.testing)
    robolectricSdk(libs.robolectric.android.all)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.room.testing)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
