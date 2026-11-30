plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "de.tomat3.bilderrahmen"
    compileSdk = 35

    defaultConfig {
        applicationId = "de.tomat3.bilderrahmen"
        // Der Rahmen CF106F läuft mit Android 6.0.1
        minSdk = 23
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1"
    }

    buildTypes {
        debug {
            // Installiert wird der Debug-Build per ADB; signiert mit dem Debug-Schlüssel des Build-Rechners
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    lint {
        // Absichtlich alte APIs für Android 6 (IntentService, Wake-Lock-Flags)
        disable += setOf("Deprecated", "Wakelock", "WakelockTimeout", "ExpiredTargetSdkVersion", "OldTargetApi")
        abortOnError = true
    }

    applicationVariants.all {
        outputs.all {
            (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl).outputFileName =
                "bilderrahmen-${versionName}.apk"
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
