plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
// Stable release date for reproducible builds.
val buildDateJst = "2026/12/25"

android {
    namespace = "com.example.myreminder"
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    defaultConfig {
        applicationId = "io.github.plainworkslab.holidayskipreminder"
        minSdk = 26
        targetSdk = 36
        versionCode = 16
        versionName = "1.0"
        buildConfigField("String", "BUILD_DATE_JST", "\"$buildDateJst\"")
    }
    buildTypes {
        release {
            vcsInfo { include = false }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    // Omit environment-specific metadata and native strip tool variation.
    dependenciesInfo { includeInApk = false; includeInBundle = false }
    packaging { jniLibs { keepDebugSymbols += "**/*.so" } }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.08.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.xerial:sqlite-jdbc:3.54.1.0")
}
