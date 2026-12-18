import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.focusguard.phone"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "app.priyamx.blocker"
        minSdk = 29
        targetSdk = 35
        versionCode = 12
        versionName = "2.3"
        // 2.3: the support unlock-code secret. Like the signing key, it is NOT in git.
        val unlockProps = Properties().apply {
            val f = rootProject.file("signing/unlock.properties")
            if (f.exists()) f.inputStream().use { load(it) }
        }
        buildConfigField("String", "UNLOCK_SECRET", "\"" + unlockProps.getProperty("unlockSecret", "") + "\"")
    }
    buildFeatures { buildConfig = true }

    // The signing key lives in signing/ but is NOT in git (public repo; see .gitignore). Every
    // update must be signed with the same key or Android refuses to install it over the old one,
    // so the owner keeps a private copy of signing/ and puts it back before a release build.
    val keyProps = Properties().apply {
        val f = rootProject.file("signing/keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    signingConfigs {
        create("release") {
            storeFile = file(keyProps.getProperty("storeFile", "missing.jks"))
            storePassword = keyProps.getProperty("storePassword")
            keyAlias = keyProps.getProperty("keyAlias")
            keyPassword = keyProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
