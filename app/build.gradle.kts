import java.io.StringReader
import java.util.Properties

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

/** Azure key and region (SPEC 4.5). Read from local.properties only. Not committed or shown in logs */
val localProperties = Properties().apply {
  providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.orNull
    ?.let { load(StringReader(it)) }
}
fun localProperty(name: String): String = (localProperties.getProperty(name) ?: "").trim()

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
    buildConfigField("String", "AZURE_SPEECH_KEY", "\"${localProperty("azure.speech.key")}\"")
    buildConfigField("String", "AZURE_SPEECH_REGION", "\"${localProperty("azure.speech.region")}\"")
  }

  // Release signing (SPEC 4.5): only when all four release.* entries are in local.properties.
  // The key file stays outside the repository; passwords are never committed or logged
  val releaseStoreFile = localProperty("release.storeFile")
  val releaseSigningReady = releaseStoreFile.isNotEmpty() && file(releaseStoreFile).exists() &&
    listOf("release.storePassword", "release.keyAlias", "release.keyPassword").all { localProperty(it).isNotEmpty() }
  signingConfigs {
    if (releaseSigningReady) {
      create("release") {
        storeFile = file(releaseStoreFile)
        storePassword = localProperty("release.storePassword")
        keyAlias = localProperty("release.keyAlias")
        keyPassword = localProperty("release.keyPassword")
      }
    }
  }

  buildTypes {
    debug {
      // A separate app next to the release one, so that trying new builds never touches the real records
      applicationIdSuffix = ".debug"
      versionNameSuffix = "-dev"
    }
    release {
      // No R8 shrinking: keeps the Azure Speech SDK and Room working without keep rules
      isMinifyEnabled = false
      if (releaseSigningReady) signingConfig = signingConfigs.getByName("release")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }
}

dependencies {
  implementation(project(":core"))
  implementation(project(":data"))
  implementation(project(":designsystem"))
  implementation(project(":feature-components"))
  implementation(project(":feature-vocab"))
  implementation(project(":feature-rewards"))
  implementation(project(":pronunciation"))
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
