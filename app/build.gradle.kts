import com.android.build.api.variant.HostTestBuilder

plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "dev.module.betterstatusbar"
    compileSdk = 37
    compileSdkMinor = 1
    buildToolsVersion = "37.0.0"
    androidResources.localeFilters += listOf("en", "zh", "zh-rCN")
    testOptions.unitTests.isIncludeAndroidResources = true
    buildFeatures {
        buildConfig = true
    }

    fun git(vararg args: String): String = providers.exec {
        commandLine("git", *args)
    }.standardOutput.asText.get().trim()

    val dirty = runCatching { git("status", "--porcelain").isNotEmpty() }.getOrDefault(false)
    val commitCount = runCatching { git("rev-list", "--count", "HEAD").toInt() }.getOrDefault(1) +
            if (dirty) 1 else 0
    val versionSuffix = if (dirty) "-dirty" else ""
    val appVersionName = providers.gradleProperty("appVersionName").get()

    defaultConfig {
        applicationId = "dev.module.betterstatusbar"
        minSdk = 33
        targetSdk = 36
        versionCode = commitCount
        versionName = "${appVersionName}${versionSuffix}"
    }

    signingConfigs {
        create("release") {
            val keystoreFile = System.getenv("KEYSTORE_FILE_PATH")
            if (keystoreFile != null && file(keystoreFile).exists()) {
                storeFile = file(keystoreFile)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (signingConfigs.getByName("release").storeFile != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Include the release variant in the standard test task, including its Android resources.
androidComponents.beforeVariants(androidComponents.selector().withBuildType("release")) { variant ->
    variant.hostTests[HostTestBuilder.UNIT_TEST_TYPE]?.apply {
        enable = true
        includeAndroidResources = true
    }
}

// SESL supplies these AndroidX and Material classes under their original package names.
configurations.configureEach {
    listOf("core", "core-ktx", "customview", "coordinatorlayout", "drawerlayout",
        "viewpager2", "viewpager", "appcompat", "fragment", "fragment-ktx", "preference",
        "recyclerview", "slidingpanelayout", "swiperefreshlayout").forEach {
        exclude(group = "androidx.${it.removeSuffix("-ktx")}", module = it)
    }
    exclude(group = "com.google.android.material", module = "material")
}

dependencies {
    compileOnly(libs.libxposed.api)
    testImplementation(libs.libxposed.api)
    implementation(libs.oneui.design) {
        // This module never uses the optional QR scanner.
        exclude(group = "androidx.camera")
        exclude(group = "com.google.android.gms")
        exclude(group = "com.google.mlkit")
        exclude(group = "com.google.zxing")
    }
    testImplementation(libs.robolectric)
    testImplementation(libs.junit)
    testImplementation(libs.mockito.core)
}
