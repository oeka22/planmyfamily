plugins { id("com.android.application") }

// Fester Signaturschlüssel im Repository (wie bei Miqat): Updates lassen sich über die alte Version installieren.
val buildNo: Int = (System.getenv("PMF_BUILD_NUMBER") ?: "1").toInt()

android {
    namespace = "de.planmyfamily.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "de.planmyfamily.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 100 + buildNo
        versionName = "1.10.$buildNo"
    }
    // Zwei Varianten mit gleicher App-ID (Wechsel per Update möglich):
    //  standard: ohne Benachrichtigungszugriff → installiert sich normal über den Browser
    //  ortung:   mit Findmykids-Benachrichtigungszugriff → Play Protect blockiert die Installation über den Browser
    //  alt:      für alte Tablets ab Android 7.0; eigene index.html aus tools/alte-tablets.mjs (src/alt/assets/www)
    flavorDimensions += "variant"
    productFlavors {
        create("standard") { dimension = "variant" }
        create("ortung") { dimension = "variant"; versionNameSuffix = "-ortung" }
        create("alt") { dimension = "variant"; versionNameSuffix = "-alt"; minSdk = 24 }
    }
    signingConfigs {
        create("release") {
            storeFile = file("planmyfamily.keystore")
            storePassword = "PmfKalkan2026"
            keyAlias = "pmf"
            keyPassword = "PmfKalkan2026"
        }
    }
    buildTypes {
        getByName("release") { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("release") }
        getByName("debug") { signingConfig = signingConfigs.getByName("release") }
    }
    lint { abortOnError = false; checkReleaseBuilds = false }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
