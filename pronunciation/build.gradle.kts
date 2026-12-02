plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.compose)
}

// Pronunciation module (SPEC 7). Independent: depends on no other module except designsystem
android {
  namespace = "io.github.ito2takumi.lexiconquest.pronunciation"
  compileSdk {
    version = release(37) {
      minorApiLevel = 2
    }
  }

  defaultConfig {
    minSdk = 26
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
  }
}

dependencies {
  implementation(project(":designsystem"))
  implementation(libs.azure.speech)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
  debugImplementation(libs.androidx.compose.ui.tooling)
  testImplementation(libs.junit)
}
