import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

val envProps = Properties().apply {
  val envFile = rootProject.file(".env")
  if (envFile.exists()) {
    envFile.inputStream().use { load(it) }
  }
}

fun resolveEnvConfig(key: String, defaultValue: String): String {
  val raw = envProps.getProperty(key)?.takeIf { it.isNotBlank() }
    ?: System.getenv(key)?.takeIf { it.isNotBlank() }
    ?: return defaultValue
  val cleaned = raw
    .trim()
    .removePrefix("$key=")
    .trim()
    .trim('"', '\'')
    .replace(Regex("\\s+"), "")
  return cleaned.ifEmpty { defaultValue }
}

fun resolveStartioAppId(key: String, defaultValue: String): String {
  val candidate = resolveEnvConfig(key, defaultValue)
  return if (Regex("^\\d{6,12}$").matches(candidate)) {
    candidate
  } else {
    logger.warn("Invalid $key format detected; falling back to default Start.io App ID.")
    defaultValue
  }
}

fun resolveUnityGameId(key: String, defaultValue: String): String {
  val candidate = resolveEnvConfig(key, defaultValue)
  if (candidate.isEmpty()) return defaultValue
  return if (Regex("^\\d{5,12}$").matches(candidate)) {
    candidate
  } else {
    logger.warn("Invalid $key format detected; falling back to default Unity Game ID.")
    defaultValue
  }
}

fun resolvePlacementId(key: String, defaultValue: String): String {
  val candidate = resolveEnvConfig(key, defaultValue)
  return if (Regex("^[A-Za-z0-9_\\-]{2,64}$").matches(candidate)) {
    candidate
  } else {
    logger.warn("Invalid $key format detected; falling back to $defaultValue.")
    defaultValue
  }
}

fun resolveGitHubRepo(key: String, defaultValue: String): String {
  val candidate = resolveEnvConfig(key, defaultValue)
    .removePrefix("https://github.com/")
    .removePrefix("http://github.com/")
    .trim('/')
  if (candidate.isEmpty()) return defaultValue
  return if (Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$").matches(candidate)) {
    candidate
  } else {
    logger.warn("Invalid $key format detected; expected owner/repo.")
    defaultValue
  }
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.example.ateliermerveilles"
    minSdk = 24
    targetSdk = 36
    versionCode = 8
    versionName = "1.4.3"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    val startioAppId = resolveStartioAppId("STARTIO_APP_ID", "211263725")
    val unityGameId = resolveUnityGameId("UNITY_GAME_ID", "800528033")
    val unityRewardedPlacement = resolvePlacementId("UNITY_REWARDED_PLACEMENT", "BP_Rewarded_Android")
    val unityInterstitialPlacement = resolvePlacementId("UNITY_INTERSTITIAL_PLACEMENT", "BP_Interstitial_Android")
    val unityBannerPlacement = resolvePlacementId("UNITY_BANNER_PLACEMENT", "BP_Banner_Android")
    val unityTestMode =
      resolveEnvConfig("UNITY_TEST_MODE", "false").toBooleanStrictOrNull() ?: false
    val githubRepo = resolveGitHubRepo("GITHUB_REPO", "")
    val requireOfficialStoreInstall =
      resolveEnvConfig("REQUIRE_OFFICIAL_STORE_INSTALL", "false").toBooleanStrictOrNull() ?: false

    manifestPlaceholders["startioAppId"] = startioAppId
    buildConfigField("String", "STARTIO_APP_ID", "\"$startioAppId\"")
    buildConfigField("String", "UNITY_GAME_ID", "\"$unityGameId\"")
    buildConfigField("String", "UNITY_REWARDED_PLACEMENT", "\"$unityRewardedPlacement\"")
    buildConfigField("String", "UNITY_INTERSTITIAL_PLACEMENT", "\"$unityInterstitialPlacement\"")
    buildConfigField("String", "UNITY_BANNER_PLACEMENT", "\"$unityBannerPlacement\"")
    buildConfigField("boolean", "UNITY_TEST_MODE", unityTestMode.toString())
    buildConfigField("String", "GITHUB_REPO", "\"$githubRepo\"")
    buildConfigField("boolean", "REQUIRE_OFFICIAL_STORE_INSTALL", requireOfficialStoreInstall.toString())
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

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
  ignoreList.add("STARTIO_APP_ID")
  ignoreList.add("UNITY_GAME_ID")
  ignoreList.add("UNITY_REWARDED_PLACEMENT")
  ignoreList.add("UNITY_INTERSTITIAL_PLACEMENT")
  ignoreList.add("UNITY_BANNER_PLACEMENT")
  ignoreList.add("UNITY_TEST_MODE")
  ignoreList.add("GITHUB_REPO")
  ignoreList.add("REQUIRE_OFFICIAL_STORE_INSTALL")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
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
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  // implementation(libs.androidx.room.ktx)
  // implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
  // implementation(libs.play.services.ads)
  implementation(libs.startio.inapp.sdk)
  implementation(libs.unity.ads)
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
