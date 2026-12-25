plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

android {
  namespace = "com.rog.cetracontrol.wear"
  compileSdk = 36

  defaultConfig {
    // Must match the phone companion applicationId so Wearable Data Layer syncs seamlessly!
    applicationId = "com.rog.cetracontrol"
    minSdk = 30
    targetSdk = 36
    versionCode = 1001
    versionName = "1.0.0"
  }

  signingConfigs {
    getByName("debug") {
      storeFile = rootProject.file("cetra-debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  implementation(project(":shared"))

  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material.icons.extended)

  // Wear OS Compose Material 3
  implementation(libs.androidx.wear.compose.material3)
  implementation(libs.androidx.wear.compose.foundation)
  implementation(libs.androidx.wear.compose.navigation)
  debugImplementation(libs.androidx.wear.compose.ui.tooling)

  // Wear OS Tiles & ProtoLayout Material 3 (Interactive Watch Widget)
  implementation(libs.androidx.wear.tiles)
  implementation(libs.androidx.wear.protolayout)
  implementation(libs.androidx.wear.protolayout.material3)
  implementation(libs.androidx.wear.protolayout.expression)
  implementation(libs.guava)
  debugImplementation(libs.androidx.wear.tiles.tooling)
  implementation(libs.androidx.wear.tiles.tooling.preview)

  // Wear OS Watch Face Complications
  implementation(libs.androidx.wear.watchface.complications.data.source.ktx)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}
