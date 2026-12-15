import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.x13labs.remindercall"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.x13labs.remindercall"
        minSdk = 26          // أندرويد 8 وطالع
        targetSdk = 35
        versionCode = 5
        versionName = "2.1"

        // عنوان سيرفر Nudge العام (ما فيه أي سر). كل تلفون بياخد رابط شخصي منه أول ما يشتغل.
        // لتشغّل سيرفرك الخاص: ./gradlew assembleRelease -PnudgeServer=https://...
        val server = (project.findProperty("nudgeServer") as String?) ?: "https://reminder-call.basira-app.workers.dev"
        buildConfigField("String", "NUDGE_SERVER", "\"$server\"")
    }

    buildFeatures {
        buildConfig = true
    }

    // مفتاح التوقيع للنسخة الرسمية: محفوظ برّا المشروع (~/.nudge)، ومعلوماته بـ keystore.properties (مو بـ git)
    val keystoreFile = rootProject.file("keystore.properties")
    signingConfigs {
        if (keystoreFile.exists()) {
            val props = Properties().apply { keystoreFile.inputStream().use { load(it) } }
            create("release") {
                storeFile = file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystoreFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin { compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
}

dependencies {
    implementation("com.google.firebase:firebase-messaging:24.1.0")
    testImplementation("junit:junit:4.13.2")
}
