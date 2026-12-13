plugins {
    id("bundle.libraries")
}

dependencies {
    // Excluded dependencies are either not required, or already included by Minecraft

    bundled(libs.jda) {
        // JDA usually includes support for voice, which we don't need. SLF4J is also already
        // included in Minecraft already, so we don't need that.
        exclude(group = "club.minnced", module = "opus-java")
        exclude(group = "com.google.crypto.tink", module = "tink")
        exclude(group = "org.slf4j")
    }

    bundled(libs.jemoji) {
        // JSpecify is already pulled in by Minecraft.
        exclude(group = "org.jspecify")
    }

    bundled(libs.simpleast)

    implementation(project(":seers-core"))
    implementation(project(":seers-text"))

    // Optional dependencies are compile-only
    compileOnly(project(":seers-afk"))
    compileOnly(project(":seers-digest"))
    compileOnly(project(":seers-leaders"))
    compileOnly(project(":seers-resource-zones"))

    testImplementation(testFixtures(project(":seers-core")))
    gametestImplementation(testFixtures(project(":seers-core")))
}
