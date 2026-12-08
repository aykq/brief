plugins {
    id("com.android.application")
}

android {
    namespace = "org.aykq.brief"
    compileSdk = 36

    defaultConfig {
        applicationId = "org.aykq.brief"
        minSdk = 26
        targetSdk = 36
        versionCode = providers.gradleProperty("briefVersionCode").orNull?.toInt() ?: 1
        versionName = providers.gradleProperty("briefVersionName").orNull ?: "0.1.0"
    }

    val releaseKeystore = providers.environmentVariable("BRIEF_RELEASE_KEYSTORE").orNull
    val releasePassword = providers.environmentVariable("BRIEF_RELEASE_KEYSTORE_PASSWORD").orNull
    signingConfigs {
        if (releaseKeystore != null && releasePassword != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = releasePassword
                keyAlias = "brief"
                keyPassword = releasePassword
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
