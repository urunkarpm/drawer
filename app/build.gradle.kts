import java.util.Properties
import java.io.FileInputStream

plugins {
    id("drawer.android.application")
    id("drawer.android.application.compose")
    id("drawer.android.hilt")
}

android {
    namespace = "com.urunkarpm.drawer"

    defaultConfig {
        applicationId = "com.urunkarpm.drawer"
        versionCode = 55
        versionName = "2.10.22"
    }

    val keystoreFile = rootProject.file("keystore/drawer-release.jks")
    val keystorePropsFile = rootProject.file("keystore.properties")
    val keystoreProps = Properties().apply {
        if (keystorePropsFile.exists()) {
            FileInputStream(keystorePropsFile).use { load(it) }
        }
    }
    fun signingSecret(key: String, envVar: String): String? =
        keystoreProps.getProperty(key)?.takeIf { it.isNotBlank() }
            ?: System.getenv(envVar)?.takeIf { it.isNotBlank() }

    val storePasswordSecret = signingSecret("storePassword", "DRAWER_STORE_PASSWORD")
    val keyAliasSecret = signingSecret("keyAlias", "DRAWER_KEY_ALIAS")
    val keyPasswordSecret = signingSecret("keyPassword", "DRAWER_KEY_PASSWORD")
    val hasReleaseSigning = keystoreFile.exists() &&
        storePasswordSecret != null &&
        keyAliasSecret != null &&
        keyPasswordSecret != null

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = keystoreFile
                storePassword = storePasswordSecret
                keyAlias = keyAliasSecret
                keyPassword = keyPasswordSecret
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ""
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:data"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))

    implementation(project(":feature:home"))
    implementation(project(":feature:dock"))
    implementation(project(":feature:groups"))
    implementation(project(":feature:notifications"))
    implementation(project(":feature:iconpacks"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:todo"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
}
