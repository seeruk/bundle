plugins {
    id("bundle.mod")
}

dependencies {
    implementation(project(":seers-core"))
    implementation(project(":seers-text"))
    // Resource Zones works without Scry, so it only compiles against Scry's API, which Scry has
    compileOnly(libs.scry.api)

    testImplementation(testFixtures(project(":seers-core")))
    gametestImplementation(testFixtures(project(":seers-core")))
}
