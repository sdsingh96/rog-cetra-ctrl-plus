plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.serialization)
}

android {
  namespace = "com.rog.cetracontrol.shared"
  compileSdk = 36

  defaultConfig {
    minSdk = 26
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  implementation(libs.androidx.core.ktx)
  api(libs.kotlinx.serialization.json)
  api(libs.kotlinx.coroutines.android)
  api(libs.kotlinx.coroutines.play.services)
  api(libs.play.services.wearable)
  api(libs.androidx.datastore.preferences)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}
