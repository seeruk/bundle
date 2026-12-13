plugins {
    id("bundle.mod")
}

dependencies {
    gametestImplementation(testFixtures(project(":seers-core")))
}
