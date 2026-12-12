plugins {
    id("bundle.mod")
}

dependencies {
    testImplementation(testFixtures(project(":seers-core")))
}

// Lets the tests make native calls without Java warning about it
tasks.withType<Test>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}
