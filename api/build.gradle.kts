plugins { id("com.android.library") }
group = "com.lavacrafter.plugins"
version = "0.2.0-poc.1"
android {
    namespace = "com.lavacrafter.plugin.api"
    compileSdk = 37
    defaultConfig { minSdk = 24 }
    buildFeatures { aidl = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
