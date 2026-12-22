import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// La versión de la app se define solo en android/VERSION (es independiente de la del backend y el frontend).
val appVersion = rootProject.file("VERSION").readText().trim()
val (vMajor, vMinor, vPatch) = appVersion.split(".").map { it.toInt() }

// Servidor al que se conecta la app, con el prefijo de despliegue si lo hay. Para desarrollo: -PserverUrl=http://10.0.2.2:8000
val serverUrl = (findProperty("serverUrl") as String? ?: "https://bitacora.sigifredo.dev").trimEnd('/')

android {
    namespace = "app.bitacora"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.bitacora"
        minSdk = 36
        targetSdk = 36
        versionCode = vMajor * 10000 + vMinor * 100 + vPatch
        versionName = appVersion
        buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
        // HTTP sin cifrar solo cuando se compila contra un servidor http://.
        manifestPlaceholders["cleartext"] = serverUrl.startsWith("http://")
        // La app solo está en español: se descartan las traducciones que traen las librerías.
        resourceConfigurations += listOf("es")
    }

    // Firma de release: credenciales en keystore.properties (fuera de git). Sin ese archivo el release queda sin firmar.
    val keystoreFile = rootProject.file("keystore.properties")
    val signing = if (keystoreFile.exists()) {
        signingConfigs.create("release") {
            val p = Properties().apply { keystoreFile.inputStream().use { load(it) } }
            storeFile = file(p.getProperty("storeFile"))
            storePassword = p.getProperty("storePassword")
            keyAlias = p.getProperty("keyAlias")
            keyPassword = p.getProperty("keyPassword")
        }
    } else null

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signing
        }
    }

    // Bloque cifrado de dependencias que solo usa Play Console; no aporta nada a un APK distribuido directamente.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        resources {
            excludes += listOf("/META-INF/*.version", "/META-INF/LICENSE*", "/META-INF/NOTICE*", "/META-INF/AL2.0", "/META-INF/LGPL2.1", "/kotlin/**", "/DebugProbesKt.bin")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Pruebas en la JVM. `org.json` viene con Android, pero en las pruebas locales es un esqueleto que lanza excepciones.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
