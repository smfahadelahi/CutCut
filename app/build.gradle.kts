plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}
android {
    namespace = "com.cutcut.editor"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.cutcut.editor"
        minSdk = 26
        targetSdk = 35
        val codeOverride = providers.environmentVariable("CUTCUT_VERSION_CODE").orNull
        val actualCode = codeOverride?.toInt() ?: 1
        require(actualCode in 1..2_100_000_000) { "Invalid Android versionCode" }
        versionCode = actualCode
        versionName = providers.environmentVariable("CUTCUT_VERSION_NAME").orNull ?: "0.1.0-dev"
    }
    signingConfigs {
        create("signedRelease") {
            providers.environmentVariable("CUTCUT_KEYSTORE_PATH").orNull?.let { storeFile = file(it) }
            storePassword = providers.environmentVariable("CUTCUT_STORE_PASSWORD").orNull
            keyAlias = providers.environmentVariable("CUTCUT_KEY_ALIAS").orNull
            keyPassword = providers.environmentVariable("CUTCUT_KEY_PASSWORD").orNull
        }
    }
    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("signedRelease")
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation(project(":core-timeline"))
    implementation(project(":core-model"))
    implementation(libs.serialization.json)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.tooling.preview)
    implementation(libs.activity.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.media3.transformer)
    implementation(libs.media3.effect)
}

// Guard against accidentally passing CI with the DSP unit tests undiscovered.
tasks.withType<Test>().configureEach {
    if (name == "testDebugUnitTest") {
        doLast {
            val reports = layout.buildDirectory.dir("test-results/testDebugUnitTest").get().asFile
                .listFiles { file -> file.name.startsWith("TEST-") && file.extension == "xml" }.orEmpty()
            val parser = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
            val count = reports.sumOf { parser.parse(it).documentElement.getAttribute("tests").toInt() }
            println("Android unit tests executed: $count")
            check(count >= 6) { "Expected at least 6 Android unit tests, found $count" }
        }
    }
}
