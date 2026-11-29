plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.2.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21"
}
val k80Compat = providers.gradleProperty("k80Compat").orNull == "true"

android {
    namespace = "com.filmritual.camera"
    compileSdk = 36
    defaultConfig {
        applicationId = if (k80Compat) "org.codeaurora.snapcam" else "com.filmritual.camera.cube"
        minSdk = 30
        targetSdk = 36
        versionCode = if (k80Compat) 2 else 26
        versionName = if (k80Compat) "0.3.10-k80.2" else "0.3.10-cube.10"
        resValue("string", "app_name", if (k80Compat) "Curtayn K80 Compat" else "Curtayn CUBE")
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
    androidResources { noCompress += "wav" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
tasks.withType<Test>().configureEach {
    maxHeapSize = "2048m"
    systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
    systemProperty("sun.net.client.defaultConnectTimeout", "30000")
    systemProperty("sun.net.client.defaultReadTimeout", "60000")
}
dependencies {
    val cameraX = "1.5.3"
    implementation("androidx.camera:camera-camera2:$cameraX")
    implementation("androidx.camera:camera-lifecycle:$cameraX")
    implementation("androidx.camera:camera-view:$cameraX")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.exifinterface:exifinterface:1.4.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
