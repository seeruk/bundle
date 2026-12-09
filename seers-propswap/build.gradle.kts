plugins {
    id("bundle.mod")
}

dependencies {
    implementation(project(":seers-core"))
    implementation(project(":seers-text"))

    // Lets claim mods refuse PropSwapping in their claims. It's a small library meant to be
    // bundled, so servers don't need to install it.
    implementation(libs.common.protection.api)
    include(libs.common.protection.api)

    testImplementation(testFixtures(project(":seers-core")))
    gametestImplementation(testFixtures(project(":seers-core")))
}
