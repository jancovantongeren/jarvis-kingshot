plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android { namespace = "nl.jarvis.kingshot"; compileSdk = 35
 defaultConfig { applicationId = "nl.jarvis.kingshot"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "0.1" }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
}
dependencies { implementation("com.google.mlkit:text-recognition:16.0.1") }
