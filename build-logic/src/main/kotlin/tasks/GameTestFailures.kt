package tasks

import org.gradle.api.GradleException
import java.io.File

/**
 * Reads which GameTests failed, and why, from a GameTest server's log.
 */
object GameTestFailures {
    // How Vanilla logs a required test failing, e.g. "mod-gametest:some_test failed at 1, 4, -6!
    // Should have…". Optional tests are logged differently, and don't fail the run.
    private val FAILURE = Regex("""(\S+) failed at [-\d, ]+! (.*)""")

    /**
     * Throws if the game exited with an error, naming each test that failed and why, or pointing
     * to the log if none did (e.g. if the game crashed).
     *
     * @param exitValue The game's exit value.
     * @param log       The game's log from the run.
     */
    fun throwIfFailed(exitValue: Int, log: File) {
        if (exitValue == 0) {
            return
        }

        val failures = if (log.exists()) log.readLines().mapNotNull(::failure) else emptyList()
        if (failures.isEmpty()) {
            throw GradleException("The game exited with $exitValue, see its log: $log")
        }
        val tests = if (failures.size == 1) "GameTest" else "GameTests"
        throw GradleException("${failures.size} $tests failed:\n" + failures.joinToString("\n") { "- $it" })
    }

    // The test and why it failed, if the line says one did
    private fun failure(line: String): String? {
        val match = FAILURE.find(line) ?: return null
        return "${match.groupValues[1]}: ${match.groupValues[2]}"
    }
}
