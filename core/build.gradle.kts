plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.masjidlink.core"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(platform(libs.firebase.bom))
    api(libs.firebase.firestore)
    api(libs.firebase.auth)
    api(libs.coroutines.android)
    api(libs.coroutines.play.services)
    api(libs.serialization.json)
    api(libs.androidx.datastore.preferences)
    api(libs.adhan)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
