// Lets a mod bundle non-mod libraries into its jar, with a `bundled` dependency, e.g.:
//   dependencies { bundled(libs.jda) }
plugins {
    id("bundle.mod")
}

// We create a new dependency scope to hold our top-level non-mod dependencies. Loom only bundles
// the libraries it's given, not their dependencies. With this approach each library they resolve
// can also be bundled.
val bundled = configurations.dependencyScope("bundled")

// Every library the bundled dependencies resolve to
val bundledLibraries = configurations.resolvable("bundledLibraries") {
    extendsFrom(bundled.get())
}

configurations.implementation {
    extendsFrom(bundled.get())
}

// Tell Loom to include all of the libraries we've resolved for "bundled" dependencies.
configurations.include {
    dependencies.addAllLater(
        bundledLibraries
            .flatMap { it.incoming.artifacts.resolvedArtifacts }
            .map { artifacts ->
                artifacts.map { project.dependencies.create(it.id.componentIdentifier.displayName) }
            })
}
