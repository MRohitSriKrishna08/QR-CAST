plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android { namespace="app.qrcast"; compileSdk=35; buildFeatures { buildConfig=true }
    defaultConfig { applicationId="app.qrcast"; minSdk=26; targetSdk=35; versionCode=1; versionName="2.0.0" }
    buildTypes { release { isMinifyEnabled=false; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"),"proguard-rules.pro") } }
    compileOptions { sourceCompatibility=JavaVersion.VERSION_17; targetCompatibility=JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget="17" }
    defaultConfig {
        val turnUrl=System.getenv("QRCAST_TURN_URL") ?: ""
        val turnUser=System.getenv("QRCAST_TURN_USERNAME") ?: ""
        val turnCredential=System.getenv("QRCAST_TURN_CREDENTIAL") ?: ""
        buildConfigField("String","TURN_URL","\"${turnUrl}\"")
        buildConfigField("String","TURN_USERNAME","\"${turnUser}\"")
        buildConfigField("String","TURN_CREDENTIAL","\"${turnCredential}\"")
    }
}
dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation(platform("androidx.compose:compose-bom:2025.01.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("io.github.webrtc-sdk:android:150.7871.10")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
