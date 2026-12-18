plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.pocketbon.app"
    compileSdk = 34
    defaultConfig { applicationId = "com.pocketbon.app"; minSdk = 29; targetSdk = 34; versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1); versionName = "1.1" }
    // 고정 서명키: 매번 같은 키로 서명하므로 삭제 없이 덮어서 업데이트할 수 있다
    signingConfigs {
        create("pocketbon") {
            storeFile = file("pocketbon.jks"); storePassword = "pocketbon"; keyAlias = "pocketbon"; keyPassword = "pocketbon"
        }
    }
    buildTypes { getByName("debug") { signingConfig = signingConfigs.getByName("pocketbon") } }
    testOptions { unitTests.isReturnDefaultValues = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.webkit:webkit:1.11.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
