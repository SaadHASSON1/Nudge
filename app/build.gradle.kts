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
        versionCode = 7
        versionName = "2.3"

        // عنوان سيرفر Nudge العام (ما فيه أي سر). كل تلفون بياخد رابط شخصي منه أول ما يشتغل.
        // لتشغّل سيرفرك الخاص: ./gradlew assembleRelease -PnudgeServer=https://...
        val server = (project.findProperty("nudgeServer") as String?) ?: "https://reminder-call.basira-app.workers.dev"
        buildConfigField("String", "NUDGE_SERVER", "\"$server\"")

        // تلفونات 64-بت بس (كل التلفونات الحديثة)، لأنو محرك الترجمة كبير
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    // المكتبات الأصلية بتنضغط جوّا الملف، فالتنزيل والتحديث أصغر
    packaging {
        jniLibs { useLegacyPackaging = true }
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
    // ترجمة الرد للغة المرسل جوّا التلفون. أول مرة بينزّل ملف اللغة (تقريباً 30 ميغا)، بعدين بلا نت
    implementation("com.google.mlkit:translate:17.0.3")
    testImplementation("junit:junit:4.13.2")
}
