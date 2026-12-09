package jr.brian.thorsm.data.integrity

import java.io.File
import java.io.IOException

/** A downloaded release zip isn't the file GitHub lists for the release: its SHA-256 differs. */
class DownloadMismatchException(val assetName: String, expected: String, actual: String) :
    IOException("$assetName has SHA-256 $actual, GitHub lists $expected")

/** Checks a downloaded release zip against the SHA-256 GitHub gives for it. */
object DownloadCheck {
    /** Throws [DownloadMismatchException] unless [file]'s SHA-256 is [expectedHex] (in any case). */
    fun verify(file: File, expectedHex: String, assetName: String = file.name) {
        val actual = FolderHashes.sha256(file)
        if (!actual.equals(expectedHex, ignoreCase = true)) throw DownloadMismatchException(assetName, expectedHex, actual)
    }
}
