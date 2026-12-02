import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

// Claves públicas de Supabase y Google Maps: local.properties, variables de entorno (GitHub Actions) o supabase.properties
val localProps = Properties().apply {
    listOf("local.properties", "supabase.properties").forEach { name ->
        val f = rootProject.file(name)
        if (f.exists()) f.inputStream().use { load(it) }
    }
}
fun cfg(key: String): String = System.getenv(key) ?: localProps.getProperty(key) ?: ""

android {
    namespace = "com.iparsan.maprog"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.iparsan.maprog"
        minSdk = 26
        targetSdk = 35
        versionCode = 11
        versionName = "1.3.1"
        buildConfigField("String", "SUPABASE_URL", "\"${cfg("SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${cfg("SUPABASE_ANON_KEY")}\"")
        // Clave de Google Maps (Maps SDK for Android). Sin clave, la app solo ofrece los mapas de OpenStreetMap.
        buildConfigField("String", "MAPS_API_KEY", "\"${cfg("MAPS_API_KEY")}\"")
        manifestPlaceholders["MAPS_API_KEY"] = cfg("MAPS_API_KEY")
    }

    // Firma fija de Maprog: así las actualizaciones se instalan encima de la versión anterior
    // y la clave de Google Maps puede restringirse a esta firma (huella SHA-1).
    // El keystore y su contraseña NO están en el repositorio: GitHub Actions los recibe como secretos
    // (KEYSTORE_BASE64 y KEYSTORE_PASSWORD). Sin ellos se firma con la clave de depuración.
    val releaseStore = rootProject.file("keystore/maprog-release.jks")
    val hasReleaseKey = releaseStore.exists() && cfg("KEYSTORE_PASSWORD").isNotBlank()
    signingConfigs {
        if (hasReleaseKey) {
            create("maprog") {
                storeFile = releaseStore
                storePassword = cfg("KEYSTORE_PASSWORD")
                keyAlias = "maprog"
                keyPassword = cfg("KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (hasReleaseKey) "maprog" else "debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/INDEX.LIST", "/META-INF/io.netty.versions.properties")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")

    // Base de datos local
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Mapas libres (OpenStreetMap)
    implementation("org.osmdroid:osmdroid-android:6.1.20")
    // Google Maps (opcional: solo se usa si hay clave y el móvil tiene Google Play)
    implementation("com.google.android.gms:play-services-maps:19.0.0")

    // Imágenes
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Parte social: Supabase (Auth + base de datos + fotos)
    implementation(platform("io.github.jan-tennert.supabase:bom:3.0.3"))
    implementation("io.github.jan-tennert.supabase:postgrest-kt")
    implementation("io.github.jan-tennert.supabase:auth-kt")
    implementation("io.github.jan-tennert.supabase:storage-kt")
    implementation("io.ktor:ktor-client-android:3.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
}
