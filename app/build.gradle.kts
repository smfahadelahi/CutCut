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
        versionCode = 1
        versionName = "0.1.0"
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
            check(count >= 4) { "Expected at least 4 Android unit tests, found $count" }
        }
    }
}
