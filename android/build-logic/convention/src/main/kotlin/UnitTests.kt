import java.time.Duration
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.gradle.kotlin.dsl.withType

/**
 * Unit tests that hang fail with their name instead of running until CI's job limit cancels the build with no clue
 * (task 32b): each test task has a time limit, and CI's log shows each test as it starts and any failure in full.
 */
internal fun Project.configureUnitTests() {
    tasks.withType<Test>().configureEach {
        timeout.set(Duration.ofMinutes(UNIT_TEST_MINUTES))
        testLogging {
            events(TestLogEvent.STARTED, TestLogEvent.FAILED, TestLogEvent.SKIPPED)
            exceptionFormat = TestExceptionFormat.FULL
        }
    }
}

private const val UNIT_TEST_MINUTES = 8L
