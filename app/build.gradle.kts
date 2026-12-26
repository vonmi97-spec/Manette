plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.vonmi.manetteconfig"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.vonmi.manetteconfig"
        minSdk = 26
        targetSdk = 34
        versionCode = 997
        versionName = "12.0"
        resValue("integer", "numero_apk", System.getenv("GITHUB_RUN_NUMBER") ?: "0")   // 5.28 : numéro de la version publiée
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }   // 5.10 : lecture du texte des photos
    }

    // Clé fixe : chaque nouvelle version s'installe par-dessus la précédente
    // La clé vient du secret GitHub SIGNING_KEY (jamais stockée dans le dépôt)
    val cle = System.getenv("SIGNING_KEY_FILE")
    signingConfigs {
        create("fixe") {
            if (cle != null) {
                storeFile = file(cle)
                storePassword = System.getenv("SIGNING_PASSWORD")
                keyAlias = "manetteconfig"
                keyPassword = System.getenv("SIGNING_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (cle != null) signingConfigs.getByName("fixe") else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.testLogging.showStandardStreams = true } } }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // 5.10 : lecture du texte d'une photo du jeu, faite sur le téléphone (modèle inclus dans l'APK)
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // Seulement pour les tests de Jeux.kt (jamais dans l'APK)
    testImplementation("junit:junit:4.13.2")
    // Vraie lecture du JSON dans les tests (celle d'Android n'existe pas hors du téléphone) ; jamais dans l'APK
    testImplementation("org.json:json:20231013")
    // 12.0 : les sous-menus sont vraiment ouverts et touchés pendant les tests ; jamais dans l'APK
    testImplementation("org.robolectric:robolectric:4.13")
}
