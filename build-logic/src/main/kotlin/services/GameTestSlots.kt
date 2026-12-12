package services

import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters

/**
 * The slots that GameTests run in. It does nothing itself, but Gradle can limit how many tasks use
 * a service at once, across every mod.
 */
abstract class GameTestSlots : BuildService<BuildServiceParameters.None>
