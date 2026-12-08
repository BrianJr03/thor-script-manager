package jr.brian.thorsm.data.log

/** Real logs from AynRamScript's research/data, copied into the test resources. */
object TestLogs {
    fun read(name: String): String =
        requireNotNull(TestLogs::class.java.classLoader?.getResource("logs/$name")) { "missing test log $name" }.readText()
}
