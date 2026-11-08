plugins { id("com.android.library") }
group = "com.lavacrafter.plugins"
version = "0.3.0-poc.1"
android {
    namespace = "com.lavacrafter.plugin.api"
    compileSdk = 37
    defaultConfig { minSdk = 24 }
    buildFeatures { aidl = true }
    aidlPackagedList.add("com/lavacrafter/plugin/api/document/IDocumentHost.aidl")
    aidlPackagedList.add("com/lavacrafter/plugin/api/ILavaPlugin.aidl")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.15.1")
}
