plugins {
    id("com.android.application")
}

android {
    namespace = "com.glasslauncher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.glasslauncher"
        minSdk = 26
        targetSdk = 34
        versionCode = 68
        versionName = "0.23.2-rollback"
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
