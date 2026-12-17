// The engine is built with a newer Kotlin than the Android tools carry.
buildscript { repositories { google(); mavenCentral() }; dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21") } }

plugins { id("com.android.application") version "9.5.3" }

android {
    namespace = "ca.itsraiden.bramble.messenger"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { applicationId = "ca.itsraiden.bramble.messenger"; minSdk = 30; targetSdk = 36; versionCode = 1; versionName = "1.0" }
    val ks = rootProject.file("../keys/bramble.jks")
    if (ks.exists()) signingConfigs.create("bramble") { storeFile = ks; storePassword = "bramble"; keyAlias = "bramble"; keyPassword = "bramble" }
    buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.findByName("bramble") ?: signingConfigs.getByName("debug") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    packaging { jniLibs.useLegacyPackaging = hasProperty("small") }
    androidResources { noCompress += "ja" }
    testOptions { unitTests { isIncludeAndroidResources = true } }
}

dependencies {
    // Firefox's engine, a real browser, so Google's sign-in and linking work as they do in Firefox.
    implementation("org.mozilla.geckoview:geckoview-arm64-v8a:162.0.20261214154921")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
