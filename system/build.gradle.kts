// What goes into both SystemUI and the launcher. The files live with the ROM, which builds them itself: see rom/source/vendor/bramble/system.
plugins { id("com.android.library"); id("org.jetbrains.kotlin.android") }
val from = rootProject.file("rom/source/vendor/bramble/system")
android {
    namespace = "ca.itsraiden.bramble.system"
    compileSdk = 35
    defaultConfig { minSdk = 30 }
    sourceSets.getByName("main") { java.setSrcDirs(listOf(from.resolve("java"))); kotlin.setSrcDirs(listOf(from.resolve("java"))); res.setSrcDirs(listOf(from.resolve("res"))) }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies { compileOnly(project(":stubs")) }
