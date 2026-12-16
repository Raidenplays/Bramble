import java.util.Properties
// Shapes of two hidden framework classes, for compiling only. The phone supplies the real ones.
plugins { `java-library` }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
val sdk = Properties().apply { val f = rootProject.file("local.properties"); if (f.exists()) f.inputStream().use { load(it) } }.getProperty("sdk.dir") ?: System.getenv("ANDROID_HOME")
dependencies { compileOnly(files("$sdk/platforms/android-35/android.jar")) }
