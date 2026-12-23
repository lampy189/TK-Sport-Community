buildscript {
    repositories { google(); mavenCentral() }
    if (file("google-services.json").isFile) {
        dependencies { classpath("com.google.gms:google-services:4.4.3") }
    }
}

plugins {
    alias(libs.plugins.android.application)
}

if (file("google-services.json").isFile) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.tksport.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.tksport.app"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL", "\"https://localhost:7207\"")
        }
        release {
            val apiUrl = providers.gradleProperty("TKSC_API_URL").orElse("https://api.invalid").get()
            require(apiUrl.startsWith("https://") && !apiUrl.contains('"') && !apiUrl.contains('\\')) { "TKSC_API_URL must be HTTPS" }
            buildConfigField("String", "API_BASE_URL", "\"$apiUrl\"")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.firebase:firebase-messaging:24.1.2")
    implementation("com.google.zxing:core:3.5.3")
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.livedata)
    implementation(libs.credentials.core)
    implementation(libs.credentials.play)
    implementation(libs.googleid)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
