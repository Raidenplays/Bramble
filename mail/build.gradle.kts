plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

android {
    namespace = "ca.itsraiden.bramble.mail"
    compileSdk = 35
    defaultConfig {
        applicationId = "ca.itsraiden.bramble.mail"; minSdk = 30; targetSdk = 35; versionCode = 1; versionName = "1.0"
        // Microsoft only lets in apps it has been told about. This is the number it gives out for ours: see README.md.
        buildConfigField("String", "MICROSOFT", "\"${findProperty("bramble.microsoft") ?: ""}\"")
        manifestPlaceholders["microsoft"] = "ca.itsraiden.bramble.mail"
    }
    val ks = rootProject.file("keys/bramble.jks")
    if (ks.exists()) signingConfigs.create("bramble") { storeFile = ks; storePassword = "bramble"; keyAlias = "bramble"; keyPassword = "bramble" }
    buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.findByName("bramble") ?: signingConfigs.getByName("debug") } }
    buildFeatures { buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources { pickFirsts += setOf("META-INF/LICENSE.md", "META-INF/NOTICE.md") } }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.maxHeapSize = "1500m" } } }
}

dependencies {
    // The same screens, bars and colours as the Hub.
    implementation(project(":system"))
    compileOnly(project(":stubs"))
    // Speaks IMAP and SMTP. EPL 2.0.
    implementation("com.sun.mail:android-mail:1.6.7")
    implementation("com.sun.mail:android-activation:1.6.7")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    // A mail server of our own to test against.
    testImplementation("com.icegreen:greenmail:1.6.15") { exclude(group = "com.sun.mail"); exclude(group = "com.sun.activation"); exclude(group = "jakarta.activation"); exclude(group = "junit") }
}
