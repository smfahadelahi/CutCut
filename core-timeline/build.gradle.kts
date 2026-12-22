plugins { kotlin("jvm") }
kotlin { jvmToolchain(17) }
dependencies {
    implementation(project(":core-model"))
    testImplementation(kotlin("test"))
    testImplementation(libs.serialization.json)
}
tasks.test { useJUnitPlatform() }
dependencies { testRuntimeOnly("org.junit.platform:junit-platform-launcher") }

// Fail CI if JUnit discovery regresses and silently skips the timeline suite.
tasks.test {
    doLast {
        val files = layout.buildDirectory.dir("test-results/test").get().asFile
            .listFiles { file -> file.name.startsWith("TEST-") && file.extension == "xml" }.orEmpty()
        val parser = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val count = files.sumOf { parser.parse(it).documentElement.getAttribute("tests").toInt() }
        println("Timeline unit tests executed: $count")
        check(count >= 21) { "Expected at least 21 timeline unit tests, found $count" }
    }
}
