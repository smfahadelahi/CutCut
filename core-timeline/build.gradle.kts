plugins { kotlin("jvm") }
kotlin { jvmToolchain(17) }
dependencies {
    implementation(project(":core-model"))
    testImplementation(kotlin("test"))
    testImplementation(libs.serialization.json)
}
tasks.test { useJUnitPlatform() }
dependencies { testRuntimeOnly("org.junit.platform:junit-platform-launcher") }
