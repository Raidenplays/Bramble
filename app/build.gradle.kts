plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

android {
    namespace = "ca.itsraiden.bramble"
    compileSdk = 35
    defaultConfig {
        applicationId = "ca.itsraiden.bramble"
        minSdk = 30
        targetSdk = 35
        versionCode = 24
        versionName = "0.18.0"
    }
    // The key lives outside git. Without it, builds fall back to your own debug key.
    val ks = rootProject.file("keys/bramble.jks")
    if (ks.exists()) signingConfigs.create("bramble") {
        storeFile = ks; storePassword = "bramble"; keyAlias = "bramble"; keyPassword = "bramble"
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("bramble") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests { isIncludeAndroidResources = true } }
}

// No runtime dependencies on purpose: it keeps the move into a ROM build simple.
dependencies {
    implementation(project(":system"))
    compileOnly(project(":stubs"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
