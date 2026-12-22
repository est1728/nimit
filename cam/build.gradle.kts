plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
}
val ver = (System.getenv("VER") ?: "1").toInt()
fun env(k: String) = System.getenv(k) ?: ""
android {
    namespace = "com.est.nimit"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.est.nimitcam"
        minSdk = 29
        targetSdk = 34
        versionCode = ver
        versionName = "1.$ver"
        buildConfigField("String", "TURN_URLS", "\"${env("TURN_URLS")}\"")
        buildConfigField("String", "TURN_USER", "\"${env("TURN_USER")}\"")
        buildConfigField("String", "TURN_PASS", "\"${env("TURN_PASS")}\"")
    }
    signingConfigs {
        create("r") {
            storeFile = file("../release.jks")
            storePassword = env("KS_PASS")
            keyAlias = env("KEY_ALIAS")
            keyPassword = env("KEY_PASS")
        }
    }
    buildTypes { release { signingConfig = signingConfigs.getByName("r") } }
    buildFeatures { buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-service:2.8.4")
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("io.getstream:stream-webrtc-android:1.1.3")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("com.google.guava:guava:33.0.0-android")
    implementation(platform("com.google.firebase:firebase-bom:33.1.2"))
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.zxing:core:3.5.3")
}
