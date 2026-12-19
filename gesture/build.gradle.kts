plugins { id("com.android.application") }
android {
    namespace = "local.ctsgesture"
    compileSdk = 36
    buildToolsVersion = "35.0.0"
    defaultConfig {
        applicationId = "local.ctsgesture"
        minSdk = 34
        targetSdk = 36
        versionCode = 2
        versionName = "0.2"
    }
    buildFeatures { aidl = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        debug { isDebuggable = false }
        release { isMinifyEnabled = false }
    }
}
dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}
