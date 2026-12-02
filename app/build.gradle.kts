plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
}

/** Copy bundled data license texts into assets (SPEC 5.7, 9). The source is only third_party/ */
abstract class CopyLicenseTexts : DefaultTask() {
  @get:InputFile
  abstract val cmudictLicense: RegularFileProperty

  @get:InputFile
  abstract val materialSymbolsLicense: RegularFileProperty

  @get:OutputDirectory
  abstract val outputDir: DirectoryProperty

  @TaskAction
  fun copy() {
    val dir = outputDir.get().asFile
    dir.mkdirs()
    cmudictLicense.get().asFile.copyTo(File(dir, "license_cmudict.txt"), overwrite = true)
    materialSymbolsLicense.get().asFile.copyTo(File(dir, "license_material_symbols.txt"), overwrite = true)
  }
}

val copyLicenseTexts = tasks.register<CopyLicenseTexts>("copyLicenseTexts") {
  cmudictLicense.set(rootProject.layout.projectDirectory.file("third_party/cmudict/LICENSE"))
  materialSymbolsLicense.set(rootProject.layout.projectDirectory.file("third_party/material-symbols/LICENSE"))
}

androidComponents {
  onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(copyLicenseTexts, CopyLicenseTexts::outputDir)
  }
}

android {
  namespace = "io.github.ito2takumi.lexiconquest"
  compileSdk {
    version = release(37) {
      minorApiLevel = 2
    }
  }

  defaultConfig {
    applicationId = "io.github.ito2takumi.lexiconquest"
    minSdk = 26
    targetSdk = 37
    versionCode = 1
    versionName = "0.1.0"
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
  implementation(project(":core"))
  implementation(project(":data"))
  implementation(project(":designsystem"))
  implementation(project(":feature-components"))
  implementation(project(":feature-vocab"))
  implementation(project(":feature-rewards"))
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.lifecycle.runtime.compose)

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  debugImplementation(libs.androidx.compose.ui.tooling)

  testImplementation(libs.junit)
}
