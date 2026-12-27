plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.prathyushin.musicgallery"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.prathyushin.musicgallery"
        minSdk = 28
        targetSdk = 37
        versionCode = 62
        versionName = "6.1.0"
    }
    flavorDimensions += "distribution"
    productFlavors {
        create("play") {
            dimension = "distribution"
        }
        create("direct") {
            dimension = "distribution"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    buildFeatures { compose = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            val ts = System.getProperty("javax.net.ssl.trustStore")
            if (!ts.isNullOrBlank()) {
                it.systemProperty("javax.net.ssl.trustStore", ts)
                it.systemProperty("javax.net.ssl.trustStoreType", System.getProperty("javax.net.ssl.trustStoreType") ?: "PKCS12")
                it.systemProperty("javax.net.ssl.trustStorePassword", System.getProperty("javax.net.ssl.trustStorePassword") ?: "changeit")
            }
        }
    }
}

dependencies {
    implementation(project(":explorer-api"))
    "directImplementation"(project(":explorer-youtube"))
    val composeBom = platform("androidx.compose:compose-bom:2026.08.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.activity:activity-compose:1.12.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.10.0")
    implementation("androidx.navigation:navigation-compose:2.9.3")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")
    implementation("androidx.javascriptengine:javascriptengine:1.1.1")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
