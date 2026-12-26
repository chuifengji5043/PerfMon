package com.perfmon.monitor.data

import java.io.BufferedWriter
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Regression coverage for the persistent-root-shell fix.
 *
 * A fake in-process shell lets us count how many times `su` is started and
 * exercise command framing, baselines, transient failures and explicit retry
 * without a rooted device. The shell is injected; production always uses
 * `ProcessBuilder("su")`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RootControllerSessionRobolectricTest {
    @Test
    fun oneShellServesIdMetricsAndProcessesWithoutStartingMoreSuProcesses() {
        val launcher = FakeShellLauncher()
        val controller = RootController(
            context = RuntimeEnvironment.getApplication(),
            shellStarter = { launcher.start() },
            suBinaryProbe = { true },
        )
        try {
            assertTrue(controller.requestAccess().granted)
            assertEquals(1, launcher.startedCount)

            controller.resetBaselines()
            Thread.sleep(35)
            val metrics = controller.collectDynamic()!!
            assertEquals(50f, metrics.cpuUsagePercent!!, 0.01f)
            assertNotNull(metrics.diskReadBytesPerSec)
            assertEquals(2, metrics.thermalZones.size)
            assertEquals(2_400_000, metrics.coreFrequencies[0]?.currentKhz)

            val firstProcesses = controller.collectProcesses()!!
            assertEquals(2, firstProcesses.totalCount)
            assertTrue(firstProcesses.processes.all { it.cpuPercent == null })

            Thread.sleep(35)
            val secondMetrics = controller.collectDynamic()!!
            assertEquals(50f, secondMetrics.cpuUsagePercent!!, 0.01f)
            val secondProcesses = controller.collectProcesses()!!
            val init = secondProcesses.processes.first { it.pid == 1 }
            assertEquals(10f, init.cpuPercent!!, 0.01f)

            // The crucial regression assertion: id, baseline, metrics and
            // process scans all share the shell opened by the single grant.
            assertEquals(1, launcher.startedCount)
            assertEquals(1, launcher.activeCount)
        } finally {
            controller.close()
        }
        assertEquals(0, launcher.activeCount)
    }

    @Test
    fun transientShellLossKeepsLastRootMetricsThenFallsBackAndOnlyRetriesOnDemand() {
        val launcher = FakeShellLauncher()
        val controller = RootController(
            context = RuntimeEnvironment.getApplication(),
            shellStarter = { launcher.start() },
            suBinaryProbe = { true },
        )
        try {
            assertTrue(controller.requestAccess().granted)
            controller.resetBaselines()
            Thread.sleep(35)
            val good = controller.collectDynamic()!!
            assertNotNull(good.cpuUsagePercent)

            // The persistent shell dies (e.g. root manager revokes/loses it).
            launcher.crashAll()
            val firstFailure = controller.collectDynamic()
            val secondFailure = controller.collectDynamic()
            assertSame(good, firstFailure)
            assertSame(good, secondFailure)
            assertTrue(controller.granted)
            assertEquals(1, launcher.startedCount)

            val thirdFailure = controller.collectDynamic()
            assertNull(thirdFailure)
            assertFalse(controller.granted)
            // No automatic su restart loop: no new prompt while failing.
            assertEquals(1, launcher.startedCount)

            // Only an explicit user retry opens exactly one new shell.
            assertTrue(controller.requestAccess().granted)
            assertEquals(2, launcher.startedCount)
            assertEquals(1, launcher.activeCount)
        } finally {
            controller.close()
        }
    }

    @Test
    fun failuresBeforeFirstGoodReadingStayInRootModeWithEmptySnapshotUntilThreshold() {
        val launcher = FakeShellLauncher()
        val controller = RootController(
            context = RuntimeEnvironment.getApplication(),
            shellStarter = { launcher.start() },
            suBinaryProbe = { true },
        )
        try {
            assertTrue(controller.requestAccess().granted)
            // Shell vanishes before any metric baseline/reading was taken.
            launcher.crashAll()

            val first = controller.collectDynamic()
            val second = controller.collectDynamic()
            assertNotNull(first)
            assertNotNull(second)
            assertNull(first!!.cpuUsagePercent)
            assertNull(second!!.cpuUsagePercent)
            assertTrue(controller.granted)
            assertEquals(1, launcher.startedCount)

            assertNull(controller.collectDynamic())
            assertFalse(controller.granted)
            assertEquals(1, launcher.startedCount)
        } finally {
            controller.close()
        }
    }

    @Test
    fun processScanFallsBackToLegacyLoopWhenPsFieldsAreUnsupported() {
        val launcher = FakeShellLauncher(failFastProcess = true)
        val controller = RootController(
            context = RuntimeEnvironment.getApplication(),
            shellStarter = { launcher.start() },
            suBinaryProbe = { true },
        )
        try {
            assertTrue(controller.requestAccess().granted)
            val processes = controller.collectProcesses()
            assertNotNull(processes)
            assertEquals(2, processes!!.totalCount)
            assertEquals(1, launcher.startedCount)
            assertEquals(1, launcher.activeCount)
        } finally {
            controller.close()
        }
    }

    private class FakeShellLauncher(private val failFastProcess: Boolean = false) {
        private val processes = mutableListOf<FakeRootProcess>()
        val startedCount: Int
            get() = processes.size
        val activeCount: Int
            get() = processes.count { it.isAlive }

        fun start(): Process {
            val process = FakeRootProcess(failFastProcess)
            processes += process
            return process
        }

        fun crashAll() {
            processes.forEach { it.destroy() }
        }
    }

    /**
     * Minimal in-process emulation of `su` + a line-oriented root shell.
     * It understands the marker-framed commands written by RootController.
     */
    private class FakeRootProcess(private val failFastProcess: Boolean = false) : Process() {
        private val alive = AtomicBoolean(true)
        private val commandOut = PipedOutputStream()
        private val commandIn = PipedInputStream(commandOut, 16 * 1024)
        private val responseOut = PipedOutputStream()
        private val responseIn = PipedInputStream(responseOut, 64 * 1024)
        private val writer = BufferedWriter(OutputStreamWriter(responseOut, Charsets.UTF_8))
        private var dynamicCall = 0
        private var processCall = 0

        init {
            Thread({
                runShell()
            }, "perfmon-fake-root-shell").apply {
                isDaemon = true
                start()
            }
        }

        override fun getOutputStream(): OutputStream = commandOut
        override fun getInputStream(): InputStream = responseIn
        override fun getErrorStream(): InputStream = ByteArrayInputStream(ByteArray(0))
        override fun exitValue(): Int {
            if (alive.get()) throw IllegalThreadStateException("fake shell still alive")
            return 0
        }

        override fun waitFor(): Int {
            while (alive.get()) Thread.sleep(10)
            return 0
        }

        override fun destroy() {
            if (!alive.compareAndSet(true, false)) return
            runCatching { commandOut.close() }
            runCatching { responseOut.close() }
            runCatching { commandIn.close() }
            runCatching { responseIn.close() }
        }

        private fun runShell() {
            try {
                commandIn.bufferedReader(Charsets.UTF_8).use { reader ->
                    var beginToken: String? = null
                    var script = StringBuilder()
                    var line = reader.readLine()
                    while (line != null && alive.get()) {
                        if (beginToken == null) {
                            val begin = parseBegin(line)
                            if (begin != null) {
                                beginToken = begin
                                script = StringBuilder()
                            }
                        } else {
                            val end = parseEnd(line)
                            if (end != null) {
                                respond(beginToken, end, script.toString())
                                beginToken = null
                                script = StringBuilder()
                            } else {
                                script.append(line).append('\n')
                            }
                        }
                        line = reader.readLine()
                    }
                }
            } catch (_: Exception) {
                // Destroying the fake process closes the pipes.
            }
        }

        private fun parseBegin(line: String): String? {
            if (!line.startsWith("echo '") || !line.endsWith("'")) return null
            val token = line.removePrefix("echo '").removeSuffix("'")
            return token.takeIf { it.contains("-BEGIN@@") }
        }

        private fun parseEnd(line: String): String? {
            if (!line.startsWith("printf ")) return null
            val marker = Regex("'(@@[^']+-END@@)'").find(line)?.groupValues?.get(1)
            return marker
        }

        private fun respond(beginToken: String, endToken: String, script: String) {
            val output = when {
                script.trim() == "id" -> "uid=0(root) gid=0(root) context=u:r:magisk:s0"
                script.contains("@@PF_STAT@@") -> dynamicOutput()
                script.contains("#STAT ") && failFastProcess && script.contains("psout=") ->
                    "#STAT cpu 100 0 100 800 0 0 0 0 0 0\n#PF_PROC_DONE"
                script.contains("#STAT ") -> processOutput()
                else -> ""
            }
            writer.write(beginToken)
            writer.newLine()
            if (output.isNotEmpty()) {
                for (outLine in output.lineSequence()) {
                    writer.write(outLine)
                    writer.newLine()
                }
            }
            writer.write(endToken)
            writer.newLine()
            writer.flush()
        }

        private fun dynamicOutput(): String {
            dynamicCall++
            val user = 100 + dynamicCall * 50
            val idle = 800 + dynamicCall * 50
            val sectorsRead = 1000 + dynamicCall * 1024
            val sectorsWritten = 500 + dynamicCall * 512
            return buildString {
                appendLine("@@PF_STAT@@")
                appendLine("cpu  $user 0 0 $idle 0 0 0 0 0 0")
                appendLine("cpu0 $user 0 0 $idle 0 0 0 0 0 0")
                appendLine("@@PF_LOAD@@")
                appendLine("0.42 0.37 0.31 1/1234 5678")
                appendLine("@@PF_MEM@@")
                appendLine("MemTotal: 8000000 kB")
                appendLine("MemAvailable: 4000000 kB")
                appendLine("Buffers: 100000 kB")
                appendLine("Cached: 1500000 kB")
                appendLine("SwapTotal: 2000000 kB")
                appendLine("SwapFree: 1800000 kB")
                appendLine("@@PF_DISK@@")
                appendLine(" 179 0 mmcblk0 100 0 $sectorsRead 5 50 0 $sectorsWritten 7 0 0 0")
                appendLine(" 179 1 mmcblk0p1 100 0 999999 5 50 0 999999 7 0 0 0")
                appendLine("@@PF_THERM@@")
                appendLine("0|cpu-0-usr|45000")
                appendLine("1|battery|32000")
                appendLine("@@PF_FREQ@@")
                appendLine("0|2400000|2800000")
                appendLine("@@PF_END@@")
            }.trimEnd()
        }

        private fun processOutput(): String {
            processCall++
            val totalTicks = 1000 + processCall * 100
            var busy = totalTicks - 800
            var idle = 800
            val initTicks = 10 + processCall * 10
            val appTicks = 20 + processCall * 5
            return buildString {
                appendLine("#STAT cpu $busy 0 100 $idle 0 0 0 0 0 0")
                appendLine(
                    "1\tinit\t128\t0\t" +
                        "1 (init) S 0 1 1 0 -1 4194560 100 0 0 0 $initTicks 0 0 0 20 0 1 0 100 100 0",
                )
                appendLine(
                    "200\tcom.example.app\t512\t1000\t" +
                        "200 (com.example.app) S 1 2 3 4 5 6 7 8 9 10 $appTicks 0 0 0 20 0 3 0 2000000000 1000 0",
                )
                appendLine("#PF_PROC_DONE")
            }.trimEnd()
        }
    }
}
