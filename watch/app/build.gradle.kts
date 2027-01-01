plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Com o AAR da Samsung em app/libs entram bioimpedância, SpO2, HRV e temperatura. Sem ele o app compila com o resto.
val samsungAar = fileTree("libs") { include("samsung-health-sensor-api*.aar") }.files.maxByOrNull { it.name }
val samsung = samsungAar != null

android {
    namespace = "br.vambora.watch"
    compileSdk = 35
    defaultConfig {
        applicationId = "br.vambora.watch"
        minSdk = 33
        targetSdk = 35
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = System.getenv("VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "dev"
    }
    // Chave de desenvolvimento, só pra instalar via ADB (não use em loja). Sem ela cada build do CI teria outra assinatura e atualizar apagaria o histórico do relógio.
    signingConfigs.getByName("debug") {
        storeFile = file("debug.keystore"); storePassword = "android"; keyAlias = "androiddebugkey"; keyPassword = "android"
    }
    sourceSets["main"].java.srcDir(if (samsung) "src/samsung/java" else "src/stub/java")
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    samsungAar?.let { implementation(files(it)) }
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.health:health-services-client:1.1.0")
    implementation("androidx.wear:wear:1.4.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.11.0")
}
