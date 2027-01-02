import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.File
import java.util.Base64
import java.util.Properties

fun decodeStrictBase64Bytes(raw: String): ByteArray? {
  val padded =
    when (raw.length % 4) {
      2 -> "$raw=="
      3 -> "$raw="
      0 -> raw
      else -> return null
    }
  return runCatching { Base64.getDecoder().decode(padded) }.getOrNull()
    ?: runCatching { Base64.getUrlDecoder().decode(padded) }.getOrNull()
}

fun resolvePbkdf2SecretHashWithState(
  rootDir: File,
  secretName: String,
  gradlePropertyValue: String? = null,
): Pair<String, String> {
  var candidateHash = System.getenv(secretName)?.trim().orEmpty()
  if (candidateHash.isEmpty()) {
    candidateHash = gradlePropertyValue?.trim().orEmpty()
  }
  val dotEnvFile = File(rootDir, ".env")
  if (candidateHash.isEmpty() && dotEnvFile.isFile) {
    val props = Properties()
    runCatching { dotEnvFile.inputStream().use { props.load(it) } }
    candidateHash = props.getProperty(secretName, "").trim()
  }
  candidateHash = candidateHash.removeSurrounding("\"").removeSurrounding("'").trim()
  if (candidateHash.isEmpty()) {
    return "" to "MISSING"
  }
  val parts = candidateHash.split('$')
  if (parts.size != 4 || parts[0] != "pbkdf2_sha256") {
    return "" to "INVALID_FORMAT"
  }
  val iterations = parts[1].toIntOrNull() ?: return "" to "INVALID_FORMAT"
  if (iterations !in 100_000..1_000_000) {
    return "" to "INVALID_FORMAT"
  }
  val rawSalt = parts[2].trim()
  val rawDigest = parts[3].trim()
  val hexRegex = Regex("^[0-9a-fA-F]+$")
  val isHex =
    rawSalt.length in 16..128 &&
      rawSalt.length % 2 == 0 &&
      rawDigest.length == 64 &&
      hexRegex.matches(rawSalt) &&
      hexRegex.matches(rawDigest)
  if (isHex) {
    val joined =
      listOf("pbkdf2_sha256", iterations.toString(), rawSalt.lowercase(), rawDigest.lowercase())
        .joinToString("$")
    return joined to "PROVISIONED"
  }
  // Also accept Base64/Base64URL-encoded PBKDF2-SHA256 salt (8..64 bytes) & digest (32 bytes)
  // and normalize to canonical lowercase hex at build time (zero bypass, identical hash security).
  val saltBytes = decodeStrictBase64Bytes(rawSalt) ?: return "" to "INVALID_FORMAT"
  val digestBytes = decodeStrictBase64Bytes(rawDigest) ?: return "" to "INVALID_FORMAT"
  if (saltBytes.size !in 8..64 || digestBytes.size != 32) {
    return "" to "INVALID_FORMAT"
  }
  val saltHex = saltBytes.joinToString("") { "%02x".format(it) }
  val digestHex = digestBytes.joinToString("") { "%02x".format(it) }
  val joined = listOf("pbkdf2_sha256", iterations.toString(), saltHex, digestHex).joinToString("$")
  return joined to "PROVISIONED"
}

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  // alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.otaforge.krmvxq"
    minSdk = 24
    targetSdk = 36
    versionCode = 122
    versionName = "1.2.0-canary.3"

    val (devCodeHash, devCodeHashState) =
      resolvePbkdf2SecretHashWithState(
        rootDir,
        "NEXTOS_DEV_CODE_HASH",
        providers.gradleProperty("NEXTOS_DEV_CODE_HASH").orNull,
      )
    val (devRecoveryHash, _) =
      resolvePbkdf2SecretHashWithState(
        rootDir,
        "NEXTOS_DEV_RECOVERY_HASH",
        providers.gradleProperty("NEXTOS_DEV_RECOVERY_HASH").orNull,
      )

    buildConfigField("String", "NEXTOS_DEV_CODE_HASH", "\"$devCodeHash\"")
    buildConfigField("String", "NEXTOS_DEV_CODE_HASH_STATE", "\"$devCodeHashState\"")
    buildConfigField("String", "NEXTOS_DEV_RECOVERY_HASH", "\"$devRecoveryHash\"")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isDebuggable = false
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Gemini API credentials are supplied by the user and encrypted on-device at runtime.
// secrets {
//   propertiesFileName = ".env"
//   defaultPropertiesFileName = ".env.example"
//   ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
// }

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  // implementation(libs.androidx.room.ktx)
  // implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // Uncomment to use Firestore:
  // implementation(libs.firebase.firestore)

  // Uncomment ALL FOUR of the following dependencies together to use Firebase Auth and Google
  // Sign-In via Credential Manager:
  // implementation(libs.firebase.auth)
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  // "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
