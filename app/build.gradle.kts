plugins {
    id("com.android.application")
}

android {
    namespace = "com.glasslauncher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.djsubterrain.pinnaclelauncher"
        minSdk = 26
        targetSdk = 34
        versionCode = 121
        versionName = "0.37.2"
    }

    // A fixed signing key kept in the repository, so every build installs over the last one.
    // Personal build key: keep the repo private.
    signingConfigs {
        getByName("debug") {
            storeFile = file("glasslauncher.keystore")
            storePassword = "glassmail"
            keyAlias = "glassmail"
            keyPassword = "glassmail"
        }
    }

    buildTypes {
        debug {
            // a debuggable app runs noticeably slower, so the build GitHub makes is not marked debuggable
            isDebuggable = false
            // drop unused code and optimise the rest (names are kept so crash logs stay readable)
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// No third-party dependencies.
