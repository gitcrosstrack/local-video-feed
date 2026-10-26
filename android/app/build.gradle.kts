plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "org.localvideofeed"
    compileSdk = 34
    defaultConfig { applicationId = "org.localvideofeed"; minSdk = 26; targetSdk = 34; versionCode = 5; versionName = "0.1.4-dev" }
    providers.gradleProperty("targetAbi").orNull?.let { target -> defaultConfig.ndk { abiFilters += target } }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("org.videolan.android:libvlc-all:3.7.0")
    testImplementation("junit:junit:4.13.2")
}
