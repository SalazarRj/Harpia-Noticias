plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

fun prop(name: String): String = (System.getenv(name)?.takeIf { it.isNotBlank() }
    ?: project.findProperty(name)?.toString() ?: "")

android {
    namespace = "com.harpia.noticias"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.harpia.noticias"
        minSdk = 26
        targetSdk = 35
        versionCode = prop("APP_VERSION_CODE").toInt()
        versionName = prop("APP_VERSION_NAME")
        buildConfigField("String", "WORKER_URL", "\"${prop("WORKER_URL").trimEnd('/')}\"")
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file(prop("SIGNING_STORE_FILE"))
            storePassword = prop("SIGNING_STORE_PASSWORD")
            keyAlias = prop("SIGNING_KEY_ALIAS")
            keyPassword = prop("SIGNING_KEY_PASSWORD")
        }
    }

    val releaseKeystore = rootProject.file(prop("SIGNING_STORE_FILE"))
    val signing = if (releaseKeystore.isFile) signingConfigs.getByName("release") else {
        logger.warn("AVISO: keystore ${releaseKeystore.path} não encontrado — assinando com a chave debug (atualização por cima pode falhar)")
        signingConfigs.getByName("debug")
    }

    flavorDimensions += "dist"
    productFlavors {
        create("directApk") {
            dimension = "dist"
            buildConfigField("boolean", "ENABLE_SELF_UPDATE", "true")
        }
        create("playStore") {
            dimension = "dist"
            buildConfigField("boolean", "ENABLE_SELF_UPDATE", "false")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signing
        }
        debug {
            signingConfig = signing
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
        checkReleaseBuilds = false
        abortOnError = false
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("com.google.android.play:review-ktx:2.0.1")
}
