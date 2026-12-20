// SPDX-License-Identifier: Apache-2.0
plugins { id("com.android.library") }
group = "com.lavacrafter.plugins"
version = "1.0.0-alpha.1"
android {
    namespace = "com.lavacrafter.plugin.sync"
    compileSdk = 37
    defaultConfig { minSdk = 24 }
    buildFeatures { aidl = true }
    aidlPackagedList.addAll(listOf(
        "com/lavacrafter/plugin/sync/SyncPeer.aidl",
        "com/lavacrafter/plugin/sync/ISyncEvents.aidl",
        "com/lavacrafter/plugin/sync/ISyncTransport.aidl",
        "com/lavacrafter/plugin/sync/ISyncReceiver.aidl"))
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    api(project(":api"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.15.1")
}
