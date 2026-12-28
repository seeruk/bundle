import org.gradle.accessors.dm.LibrariesForLibs
import services.GameTestSlots
import tasks.GameTestFailures

plugins {
    `java-library`
    `maven-publish`

    id("com.diffplug.spotless")
    id("net.fabricmc.fabric-loom")
}

val libs = the<LibrariesForLibs>()
val javaVersion = libs.versions.java.get().toInt()

// Every mod's version, from its `version.<mod>` in the root gradle.properties, whether it's in the
// build or not
val modVersions = providers.gradlePropertiesPrefixedBy("version.").get()
    .mapKeys { (key, _) -> key.removePrefix("version.") }

group = "dev.seeruk.bundle"
version = modVersions[project.name]?.let { "$it+${libs.versions.minecraft.get()}" }
    ?: throw GradleException("${project.name} needs a version.${project.name} in the root gradle.properties")

repositories {
    maven("https://maven.nucleoid.xyz/") { name = "Nucleoid" }
}

dependencies {
    minecraft(libs.minecraft)
    implementation(libs.fabric.loader)
    implementation(libs.fabric.api)

    testImplementation(libs.fabric.loader.junit)
    testImplementation(libs.junit.jupiter.params)
}

// Mods with a src/client directory get an optional client part: client-only code in its own source
// set, so it's never loaded on a dedicated server. It ships in the same jar as the rest of the mod.
val hasClient = file("src/client").exists()

loom {
    if (hasClient) {
        splitEnvironmentSourceSets()
    }

    mods {
        register(project.name) {
            sourceSet(sourceSets.main.get())
            if (hasClient) {
                sourceSet(sourceSets.getByName("client"))
            }
        }
    }
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(javaVersion)
    withSourcesJar()
}

spotless {
    java {
        princeOfSpace(libs.versions.prince.of.space.get())
            .indentStyle("SPACES")
            .indentSize(4)
            .lineLength(120)
            .javaLanguageLevel(javaVersion)
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()

    val junitDir = layout.buildDirectory.dir("junit")
    doFirst { junitDir.get().asFile.mkdirs() }

    workingDir(junitDir)
}

// Benchmarks are tests tagged "benchmark" (see core's `BenchmarkTest`), left out of the usual test
// run, as they take a while. `./gradlew :<mod>:benchmark` runs a mod's, and shows their results.
tasks.named<Test>("test") {
    useJUnitPlatform { excludeTags("benchmark") }
}

tasks.register<Test>("benchmark") {
    group = "verification"
    description = "Runs the mod's benchmarks, and shows how long each took"

    val test = sourceSets.test.get()
    testClassesDirs = test.output.classesDirs
    classpath = test.runtimeClasspath
    useJUnitPlatform { includeTags("benchmark") }
    // Each class in a JVM of its own, so its first benchmark's first run is cold
    forkEvery = 1

    // Every run is timed again, so results are never taken from an earlier run
    outputs.upToDateWhen { false }
    testLogging.showStandardStreams = true
    systemProperty("bundle.benchmarks.dir", layout.buildDirectory.dir("benchmarks").get().asFile.absolutePath)
}

val hasGameTests = file("src/gametest").exists()
val hasClientGameTests =
    file("src/gametest/java").walkTopDown()
        .any { it.isFile && it.name.endsWith("ClientGameTest.java") }

// Set up every mod with a GameTest directory to use a conventional GameTest setup.
if (hasGameTests) {
    fabricApi {
        configureTests {
            createSourceSet = true
            modId = "${project.name}-gametest"
            enableGameTests = true
            enableClientGameTests = hasClientGameTests
        }
    }

    // Each run starts with a fresh world, so nothing a test stores (e.g. nicknames) is left over
    // from earlier runs to clash with it. Loom's clearRunDirectory option doesn't do this for
    // server GameTests, so it's done here.
    val deleteGameTestWorld = tasks.register<Delete>("deleteGameTestWorld") {
        delete(layout.buildDirectory.dir("run/gameTest/world"))
    }
    tasks.named { it == "runGameTest" }.configureEach {
        dependsOn(deleteGameTestWorld)
    }

    // A failed run says which tests failed, and why, so they're at the end of the build's output,
    // rather than somewhere in the middle of the game's. Each run's log is deleted first, so an
    // older run's failures are never read if the game stops before it starts logging.
    tasks.named { it == "runGameTest" }.withType<JavaExec>().configureEach {
        val log = "logs/latest.log"
        isIgnoreExitValue = true
        doFirst { (this as JavaExec).workingDir.resolve(log).delete() }
        doLast {
            val run = this as JavaExec
            GameTestFailures.throwIfFailed(run.executionResult.get().exitValue, run.workingDir.resolve(log))
        }
    }

    // Each GameTest run starts a whole game, using several threads, so only a few run at once
    val gameTestSlots = gradle.sharedServices.registerIfAbsent("gameTestSlots", GameTestSlots::class) {
        maxParallelUsages = 4
    }
    tasks.named { it.startsWith("run") && it.endsWith("GameTest") }.configureEach {
        usesService(gameTestSlots)
    }

    // The GameTests again, with benchmarks switched on (see core's `Benchmark.requested`), for
    // benchmarks that need a running server. The benchmark task runs them too.
    loom.runs.register("benchmarkGameTest") {
        inherit(loom.runs.getByName("gameTest"))
        runDir("build/run/benchmarkGameTest")
        vmArg("-Dbundle.benchmarks.dir=${layout.buildDirectory.dir("benchmarks").get().asFile.absolutePath}")
    }
    val deleteBenchmarkGameTestWorld = tasks.register<Delete>("deleteBenchmarkGameTestWorld") {
        delete(layout.buildDirectory.dir("run/benchmarkGameTest/world"))
    }
    tasks.named { it == "runBenchmarkGameTest" }.configureEach {
        dependsOn(deleteBenchmarkGameTestWorld)
    }
    tasks.named("benchmark") {
        dependsOn("runBenchmarkGameTest")
    }
}

// Set every mod to compile against the right Java version.
tasks.withType<JavaCompile>().configureEach {
    options.release = javaVersion
}

// The first version that may break what was built against the given one, e.g. 0.3.0 for 0.2.4, or
// 2.0.0 for 1.3.0, as a minor version can break things until 1.0.0
fun nextBreaking(version: String): String {
    val (major, minor) = version.split(".").map { it.takeWhile(Char::isDigit).toInt() }
    if (major == 0) {
        return "0.${minor + 1}.0"
    }
    return "${major + 1}.0.0"
}

// Fill in the mod's version in its fabric.mod.json, the versions of the libraries it's built
// against, and each mod's version, with the first version of that mod that may break what's built
// against it (`versions` and `nextBreaking`, by mod ID). Scry's API has the first version that may
// break what's built against it too (`scryApiNextBreaking`).
tasks.withType<ProcessResources>().configureEach {
    val placeholders = mapOf(
        "version" to project.version.toString(),
        "versions" to modVersions,
        "nextBreaking" to modVersions.mapValues { (_, version) -> nextBreaking(version) },
        "fabricApiVersion" to libs.versions.fabric.api.get(),
        "placeholderApiVersion" to libs.versions.placeholder.api.get(),
        "scryApiNextBreaking" to nextBreaking(libs.versions.scry.api.get()),
    )
    inputs.properties(placeholders)

    filesMatching("fabric.mod.json") {
        expand(placeholders)
    }
}

// Inject our licence into the built jars.
tasks.jar {
    val projectName = project.name
    inputs.property("projectName", projectName)

    from(rootProject.file("LICENSE")) {
        rename { "${it}_$projectName" }
    }
}

// Tag every mod jar produced in bundle with an attribute to identify it as such.
// This allows us to easily extract all the mod jars later.
configurations.consumable("bundleJar") {
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named("bundle-mod-jar"))
    }
    outgoing.artifact(tasks.jar)
}

// Ignore the template mod.
if (project.name != "seers-template") {
    publishing {
        publications {
            create<MavenPublication>("release") {
                from(components["java"])
            }
        }
    }
}
