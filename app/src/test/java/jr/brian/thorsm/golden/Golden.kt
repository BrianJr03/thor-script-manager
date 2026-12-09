package jr.brian.thorsm.golden

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import java.io.File

/**
 * Checked-in snapshots under `src/test/resources/golden/`. A missing file fails the test; run the tests with
 * `UPDATE_GOLDEN=1` in the environment to write it (then review and commit it).
 */
object Golden {
    private const val DIR = "src/test/resources/golden"
    private const val UPDATE_ENV = "UPDATE_GOLDEN"

    fun check(name: String, actual: String) {
        val file = File(DIR, name)
        if (System.getenv(UPDATE_ENV) == "1") {
            file.parentFile?.mkdirs()
            file.writeText(actual)
            return
        }
        if (!file.isFile) fail("missing golden file ${file.path}: run the tests with $UPDATE_ENV=1 to write it")
        assertEquals("golden $name", file.readText(), actual)
    }
}
