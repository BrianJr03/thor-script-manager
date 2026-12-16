import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

/**
 * Local release signing from the git-ignored keystore.properties (see keystore.properties.example). CI signs with
 * injected properties from repository secrets instead (.github/workflows/build-release.yml). Without either, release
 * builds are unsigned.
 */
val keystoreProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}

android {
    namespace = "jr.brian.thorsm"
    compileSdk = 37

    defaultConfig {
        applicationId = "jr.brian.thorsm"
        minSdk = 33
        targetSdk = 37
        versionCode = 15
        versionName = "1.12.0"
    }

    signingConfigs {
        keystoreProps.getProperty("storeFile")?.let { store ->
            create("release") {
                storeFile = file(store)
                storePassword = keystoreProps.getProperty("storePassword")
                    ?: keystoreProps.getProperty("storePasswordFile")?.let { file(it).readText().trim() }
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword") ?: storePassword
            }
        }
    }

    buildTypes {
        debug {
            // Installs next to a release build.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            resValue("string", "app_name", "ThorSM Debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            resValue("string", "app_name", "ThorSM")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    // Robolectric focus-order tests (ui/focus/FocusOrderTestKit) need the app's resources and theme.
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(composeBom)
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    debugImplementation(libs.androidx.ui.tooling)
    // The empty activity compose-ui-test hosts content in.
    debugImplementation(libs.androidx.ui.test.manifest)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // Real org.json for unit tests (the SDK one is a stub).
    testImplementation(libs.org.json)
    // D-pad focus-order tests: Compose UI on the JVM.
    testImplementation(composeBom)
    testImplementation(libs.androidx.ui.test.junit4)
    testImplementation(libs.robolectric)
}
