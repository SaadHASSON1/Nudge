import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.x13labs.remindercall"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.x13labs.remindercall"
        minSdk = 26          // أندرويد 8 وطالع
        targetSdk = 36
        versionCode = 20
        versionName = "3.6"

        // عنوان سيرفر Nudge العام (ما فيه أي سر). كل تلفون بياخد رابط شخصي منه أول ما يشتغل.
        // لتشغّل سيرفرك الخاص: ./gradlew assembleRelease -PnudgeServer=https://...
        val server = (project.findProperty("nudgeServer") as String?) ?: "https://reminder-call.basira-app.workers.dev"
        buildConfigField("String", "NUDGE_SERVER", "\"$server\"")

        // نسخة Google Play ما بتحدّث حالها (المتجر بيحدّثها)
        buildConfigField("boolean", "PLAY", "false")

        // معالجات التلفونات بس (بلا نسخ المحاكيات x86)
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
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
            // بيشيل الكود اللي ما منستعمله من المكتبات، فالتطبيق بيصغر كتير
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystoreFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
        // نسخة المتجر: ./gradlew bundlePlay  (أذوناتها أقل: شوف src/play/AndroidManifest.xml)
        create("play") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            buildConfigField("boolean", "PLAY", "true")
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
    // الرد التلقائي: معرفة لغة الرسالة جوّا التلفون (النموذج جوّا التطبيق، بلا نت)
    implementation("com.google.mlkit:language-id:17.0.6")
    // اسحب لتحت لتحدّث بالشاشة الرئيسية
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    testImplementation("junit:junit:4.13.2")
}
