import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Chiave di firma fuori dal repo: ~/.lumo-signing/keystore.properties (mai committata).
val firma = Properties().apply {
    val f = File(System.getProperty("user.home"), ".lumo-signing/keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "it.michele.lumo"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "it.michele.lumo"
        minSdk = 25
        targetSdk = 37
        versionCode = 15
        versionName = "1.2.11"

        // Copia separata per le prove (-PprovaSuffix), che non tocca i dati dell'app vera.
        if (project.hasProperty("provaSuffix")) applicationIdSuffix = ".prova"
        // Solo per provare l'aggiornamento senza pubblicare: -PprovaManifest=http://<mac>:8000/versione.json
        val manifest = (project.findProperty("provaManifest") as String?).orEmpty()
        buildConfigField("String", "UPDATE_MANIFEST", "\"$manifest\"")
    }

    signingConfigs {
        if (firma.containsKey("storeFile")) {
            create("lumo") {
                storeFile = file(firma.getProperty("storeFile"))
                storePassword = firma.getProperty("storePassword")
                keyAlias = firma.getProperty("keyAlias")
                keyPassword = firma.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        debug {
            // Convive con la release firmata sulla stessa Fire TV (nome "Lumo Dev" in src/debug).
            applicationIdSuffix = ".debug"
        }
        release {
            signingConfigs.findByName("lumo")?.let { signingConfig = it }
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.androidx.media3.ui)
    // Audio che la Fire TV non decodifica da sola (MPEG Layer II, comune sui canali Rai). GPL-3.0.
    implementation(libs.jellyfin.media3.ffmpeg)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
}
