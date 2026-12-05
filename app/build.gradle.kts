import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

// The version is major.minor.build. major and minor are the release, raised by hand. build goes up by one every
// time an APK or bundle is built and never starts over; commit version.properties with the change.
val versionFile = rootProject.file("version.properties")
// -PkeepVersion builds the number already in the file, e.g. to sign a release as the one just tested.
val buildsApp = !project.hasProperty("keepVersion") && gradle.startParameter.taskNames.any { task ->
    listOf("assemble", "bundle", "install", "build").any { task.substringAfterLast(':').startsWith(it) }
}
val versions = versionFile.readLines().filter { "=" in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim().toInt() }
val majorVersion = versions.getValue("major")
val minorVersion = versions.getValue("minor")
val buildNumber = versions.getValue("build") + if (buildsApp) 1 else 0
if (buildsApp) versionFile.writeText("major=$majorVersion\nminor=$minorVersion\nbuild=$buildNumber\n")

// Release signing is read from a file kept out of git. Without it the release APK is left unsigned.
val keystoreFile = rootProject.file("keystore.properties")
val keystore = Properties().apply { if (keystoreFile.exists()) keystoreFile.inputStream().use(::load) }

android {
    namespace = "com.saadm.zenith"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.saadm.zenith"
        minSdk = 31
        targetSdk = 36
        // Android and Play need this to rise with every update, which build alone guarantees.
        versionCode = majorVersion * 1000 + buildNumber
        versionName = "$majorVersion.$minorVersion.$buildNumber"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystoreFile.exists()) create("release") {
            storeFile = rootProject.file(keystore.getProperty("storeFile"))
            storePassword = keystore.getProperty("storePassword")
            keyAlias = keystore.getProperty("keyAlias")
            keyPassword = keystore.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            // R8 drops unused code, and the shrinker the unused resources (most of the icon set).
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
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
        unitTests.isIncludeAndroidResources = true
        // -Proborazzi.record rewrites the screenshots; -Proborazzi.verify compares against them.
        unitTests.all { test ->
            listOf("record", "verify").filter { project.hasProperty("roborazzi.$it") }
                .forEach { test.systemProperty("roborazzi.test.$it", "true") }
        }
    }

    // Unit tests read the exported schemas as debug assets; release builds do not carry them.
    sourceSets.getByName("debug").assets.srcDir("$projectDir/schemas")

    buildFeatures {
        compose = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.foundation.layout)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.core)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.navigation.runtime.ktx)
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    add("ksp", "androidx.room:room-compiler:2.8.4")
    implementation(libs.lucide.icons)
    implementation(libs.androidx.datastore.preferences)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)


    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.room.testing)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}
