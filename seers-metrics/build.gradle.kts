plugins {
    id("bundle.libraries")
}

dependencies {
    bundled(libs.prometheus.core)
    bundled(libs.prometheus.jvm)
    bundled(libs.prometheus.httpserver)

    implementation(project(":seers-core"))

    // Optional dependencies are compile-only
    compileOnly(project(":seers-afk"))
    compileOnly(project(":seers-discord"))

    testImplementation(project(":seers-afk"))
    testImplementation(project(":seers-discord"))
    testImplementation(testFixtures(project(":seers-core")))
    gametestImplementation(project(":seers-afk"))
    gametestImplementation(testFixtures(project(":seers-core")))
}

// The dashboards aren't in the jar, so the tests that check them need to know where they are
tasks.withType<Test>().configureEach {
    val dashboards = layout.projectDirectory.dir("dashboards")
    inputs.dir(dashboards)
    systemProperty("seers.metrics.dashboards", dashboards.asFile.absolutePath)
}
