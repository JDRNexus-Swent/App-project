// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.androidApplication)
  alias(libs.plugins.kotlinCompose)
  alias(libs.plugins.kotlinSerialization)
  alias(libs.plugins.ktfmt)
  alias(libs.plugins.sonar)
  id("jacoco")
  alias(libs.plugins.google.services)
  alias(libs.plugins.ksp)
}

android {
  namespace = "com.github.se.jdrnexus"
  compileSdk = 37

  defaultConfig {
    manifestPlaceholders["MAPS_API_KEY"] = providers.gradleProperty("MAPS_API_KEY").orElse("").get()
    applicationId = "com.github.se.jdrnexus"
    minSdk = 28
    targetSdk = 34
    versionCode = 1
    versionName = "1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    vectorDrawables { useSupportLibrary = true }
  }

  // One debug key for every machine and CI run: Google sign-in only accepts APKs signed with a
  // key whose SHA-1 is registered in the Firebase project.
  signingConfigs {
    getByName("debug") {
      storeFile = file("debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(
          getDefaultProguardFile("proguard-android-optimize.txt"),
          "proguard-rules.pro",
      )
    }

    debug {
      enableUnitTestCoverage = true
      enableAndroidTestCoverage = true
    }
  }

  testCoverage { jacocoVersion = "0.8.15" }

  buildFeatures { compose = true }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }

  testOptions {
    animationsDisabled = true
    unitTests {
      isIncludeAndroidResources = true
      isReturnDefaultValues = true
    }
  }

  // Robolectric needs to be run only in debug. But its tests are placed in the shared source set
  // (test)
  // The next lines transfers the src/test/* from shared to the testDebug one
  //
  // This prevent errors from occurring during unit tests
  sourceSets.getByName("testDebug") {
    val test = sourceSets.getByName("test")

    java.directories.clear()
    java.directories.addAll(test.java.directories)
    res.directories.clear()
    res.directories.addAll(test.res.directories)
    resources.directories.clear()
    resources.directories.addAll(test.resources.directories)
  }

  sourceSets.getByName("test") {
    java.directories.clear()
    res.directories.clear()
    resources.directories.clear()
  }
}

// With AGP 9+ the JVM target is set outside the Android block.
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

sonar {
  properties {
    property("sonar.projectKey", "JDRNexus-Swent_App-project")
    property("sonar.projectName", "JDRNexus")
    property("sonar.organization", "jdrnexus-swent")
    property("sonar.host.url", "https://sonarcloud.io")
    // Comma-separated paths to the various directories containing the *.xml JUnit report files.
    // Each path may be absolute or relative to the project base directory.
    property(
        "sonar.junit.reportPaths",
        "${project.layout.buildDirectory.get()}/test-results/testDebugunitTest/",
    )
    // Paths to xml files with Android Lint issues. If the main flavor is changed, this file will
    // have to be changed too.
    property(
        "sonar.androidLint.reportPaths",
        "${project.layout.buildDirectory.get()}/reports/lint-results-debug.xml",
    )
    // Paths to JaCoCo XML coverage report files.
    property(
        "sonar.coverage.jacoco.xmlReportPaths",
        "${project.layout.buildDirectory.get()}/reports/coverage/test/debug/*.xml",
    )
    // Also read the instrumented tests (src/androidTest), which CI runs on an emulator before the
    // scan. These calls replace the values above with lists that include both kinds of tests.
    property(
        "sonar.junit.reportPaths",
        listOf(
                "${project.layout.buildDirectory.get()}/test-results/testDebugUnitTest/",
                "${project.layout.buildDirectory.get()}/outputs/androidTest-results/connected/debug/",
            )
            .joinToString(","),
    )
    property(
        "sonar.coverage.jacoco.xmlReportPaths",
        listOf(
                "${project.layout.buildDirectory.get()}/reports/coverage/test/debug/*.xml",
                "${project.layout.buildDirectory.get()}/reports/coverage/androidTest/debug/connected/*.xml",
            )
            .joinToString(","),
    )
  }
}

// When a library is used both by robolectric and connected tests, use this function
fun DependencyHandlerScope.globalTestImplementation(dep: Any) {
  androidTestImplementation(dep)
  testImplementation(dep)
}

dependencies {
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.appcompat)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.google.maps.compose)
  implementation(libs.androidx.ui.graphics)
  implementation(libs.googleid)
  implementation(libs.material)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  // Background jobs: the session reminders and their periodic sync.
  implementation(libs.androidx.work.runtime)
  testImplementation(libs.androidx.work.testing)
  implementation(platform(libs.compose.bom))
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  // Real org.json for plain JVM tests (android.jar only ships stubs)
  testImplementation(libs.org.json)
  globalTestImplementation(libs.androidx.junit)
  globalTestImplementation(libs.androidx.espresso.core)
  // Answers the system file picker in end-to-end tests (SoundboardE2ETest).
  androidTestImplementation(libs.androidx.espresso.intents)

  // ------------- Jetpack Compose ------------------
  val composeBom = platform(libs.compose.bom)
  implementation(composeBom)
  globalTestImplementation(composeBom)

  implementation(libs.compose.ui)
  implementation(libs.compose.ui.graphics)
  implementation(libs.androidx.material.icons.extended)

  // Material Design 3
  implementation(libs.compose.material3)
  // Integration with activities
  implementation(libs.compose.activity)
  // Integration with ViewModels
  implementation(libs.compose.viewmodel)
  // Android Studio Preview support
  implementation(libs.compose.preview)
  implementation(libs.coil.compose)
  implementation(libs.coil.network.okhttp)
  implementation(libs.reorderable)
  debugImplementation(libs.compose.tooling)
  // UI Tests
  globalTestImplementation(libs.compose.test.junit)
  debugImplementation(libs.compose.test.manifest)
  implementation(libs.compose.material.icons.extended)
  // --------- Kaspresso test framework ----------
  globalTestImplementation(libs.kaspresso)
  globalTestImplementation(libs.kaspresso.compose)

  // ----------       Robolectric     ------------
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.media3.test.utils)

  // ----------       FireBase        ------------
  // Firebase BoM
  implementation(platform(libs.firebase.bom))

  testImplementation(libs.mockk)

  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.firebase.storage)
  implementation(libs.firebase.messaging)
  implementation(libs.firebase.dataconnect)
  implementation(libs.geofire.android.common)
  implementation(libs.kotlinx.serialization.core)
  implementation(libs.kotlinx.coroutines.play.services)

  implementation(libs.sceneview)

  // ----------         Room          ------------
  implementation(libs.androidx.room.runtime)
  ksp(libs.androidx.room.compiler)
}

// Kaspresso pulls an old protobuf-lite that clashes with the protobuf-javalite used by Firestore
configurations
    .matching { it.name.contains("androidTest", ignoreCase = true) }
    .all { exclude(group = "com.google.protobuf", module = "protobuf-lite") }

tasks.withType<Test> {
  // Configure Jacoco for each tests
  configure<JacocoTaskExtension> {
    isIncludeNoLocationClasses = true
    excludes = listOf("jdk.internal.*")
  }
}

tasks.register("jacocoTestReport", JacocoReport::class) {
  mustRunAfter("testDebugUnitTest", "connectedDebugAndroidTest")

  reports {
    xml.required = true
    html.required = true
  }

  val fileFilter =
      listOf(
          "**/R.class",
          "**/R$*.class",
          "**/BuildConfig.*",
          "**/Manifest*.*",
          "**/*Test*.*",
          "android/**/*.*",
      )

  val debugTree =
      fileTree("${project.layout.buildDirectory.get()}/tmp/kotlin-classes/debug") {
        exclude(fileFilter)
      }

  val mainSrc = "${project.layout.projectDirectory}/src/main/java"
  sourceDirectories.setFrom(files(mainSrc))
  classDirectories.setFrom(files(debugTree))
  executionData.setFrom(
      fileTree(project.layout.buildDirectory.get()) {
        include("outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec")
        include("outputs/code_coverage/debugAndroidTest/connected/*/coverage.ec")
      }
  )
}

tasks.named("sonar") { dependsOn("createDebugUnitTestCoverageReport") }
