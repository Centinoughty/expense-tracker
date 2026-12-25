import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val localKeystoreFile = rootProject.file("keystore.properties")
val backupKeystoreFile = File(
    System.getProperty("user.home"),
    ".android/keystores/expense-tracker/keystore.properties"
)
val keystorePropertiesFile = when {
    localKeystoreFile.exists() -> localKeystoreFile
    backupKeystoreFile.exists() -> backupKeystoreFile
    else -> null
}
val keystoreProperties = Properties().apply {
    keystorePropertiesFile?.inputStream()?.use(::load)
}

android {
    namespace = "com.expensetracker.app"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.expensetracker.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 11
        versionName = "1.1.4"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        val storePath = keystoreProperties.getProperty("storeFile")
            ?: System.getenv("KEYSTORE_FILE")
        val storePass = keystoreProperties.getProperty("storePassword")
            ?: System.getenv("KEYSTORE_PASSWORD")
        val alias = keystoreProperties.getProperty("keyAlias")
            ?: System.getenv("KEY_ALIAS")
        val keyPass = keystoreProperties.getProperty("keyPassword")
            ?: System.getenv("KEY_PASSWORD")

        if (!storePath.isNullOrBlank() &&
            !storePass.isNullOrBlank() &&
            !alias.isNullOrBlank() &&
            !keyPass.isNullOrBlank()
        ) {
            val resolvedStoreFile = File(storePath).let { f ->
                if (f.isAbsolute) f else rootProject.file(storePath)
            }
            create("release") {
                storeFile = resolvedStoreFile
                storePassword = storePass
                keyAlias = alias
                keyPassword = keyPass
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfigs.findByName("release")?.let {
                signingConfig = it
            }
        }
    }

    applicationVariants.configureEach {
        if (buildType.name == "release") {
            outputs.configureEach {
                (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl).outputFileName =
                    "expense-tracker.apk"
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/INDEX.LIST"
            excludes += "/META-INF/LICENSE*"
        }
    }

    testOptions {
        unitTests.all {
            it.useJUnitPlatform()
        }
    }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(kotlin("test"))
}
