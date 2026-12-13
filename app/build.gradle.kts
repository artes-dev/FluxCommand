plugins {
    alias(libs.plugins.application)
    alias(libs.plugins.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.artesdev.fluxcommand"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "com.artesdev.fluxcommand"
        minSdk = 30
        targetSdk = 37
        versionCode = 3
        versionName = "0.1.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "rules.pro")
        }
    }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(project(":engine"))
    implementation(platform(libs.bom))
    implementation(libs.material)
    implementation(libs.icons)
    implementation(libs.activity)
    implementation(libs.lifecycle)
    implementation(libs.viewmodel)
    implementation(libs.window)
    implementation(libs.room)
    ksp(libs.compiler)
    implementation(libs.data)
    implementation(libs.shizuku)
    implementation(libs.provider)
    androidTestImplementation(platform(libs.bom))
    androidTestImplementation(libs.uitest)
    androidTestImplementation(libs.androidtest)
    androidTestImplementation(libs.runner)
}
