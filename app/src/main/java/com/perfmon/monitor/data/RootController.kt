package com.perfmon.monitor.data

import android.content.Context
import android.os.SystemClock
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStreamWriter
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

data class RootProbeResult(
    val granted: Boolean,
    val suBinaryPresent: Boolean,
    val detail: String? = null,
)

data class RootCoreFrequency(
    val currentKhz: Int?,
    val maxKhz: Int?,
)

data class RootMetrics(
    val cpuUsagePercent: Float?,
    val coreUsage: Map<Int, Float>,
    val loadAverage: Float?,
    val memInfo: MemInfoBreakdown?,
    val diskReadBytesPerSec: Long?,
    val diskWriteBytesPerSec: Long?,
    val coreFrequencies: Map<Int, RootCoreFrequency>,
    val thermalZones: List<ThermalZone>,
)

/**
 * Optional root-backed collector with a persistent `su` shell.
 *
 * Opening a new `su` process for every sample caused Magisk to show a fresh
 * "root granted" notification and occasional timeouts, which made the UI flip
 * between root and normal modes. Instead, [requestAccess] opens ONE root
 * shell after the user approves the prompt, and every later read is a marker-
 * delimited command sent to that same shell. Commands are strictly serialized
 * by the caller (see PerfMonViewModel); transient failures reuse the last good
 * metrics, and three consecutive failures release root mode until the user
 * explicitly retries.
 */
class RootController(
    @Suppress("UNUSED_PARAMETER") context: Context,
    private val shellStarter: () -> Process = {
        ProcessBuilder("su").redirectErrorStream(true).start()
    },
    private val suBinaryProbe: () -> Boolean = { detectSuBinary() },
) {
    private val probeLock = Any()
    private val commandLock = Any()
    private val dynamicLock = Any()
    private val processLock = Any()

    @Volatile
    var granted: Boolean = false
        private set

    private data class ShellLine(val text: String?, val eof: Boolean = false)

    private enum class CommandStatus {
        SUCCESS,
        TIMEOUT,
        EOF,
        ERROR,
    }

    private data class CommandOutcome(
        val status: CommandStatus,
        val output: String = "",
    )

    private class RootShellSession(
        val process: Process,
        val writer: BufferedWriter,
        val lines: LinkedBlockingQueue<ShellLine>,
        val readerThread: Thread,
    ) {
        val isAlive: Boolean
            get() = runCatching { process.isAlive }.getOrDefault(false)
    }

    private data class RawDynamicSections(
        val procStat: String?,
        val loadAverage: String?,
        val memInfo: String?,
        val diskStats: String?,
        val thermal: String?,
        val frequencies: String?,
    )

    private var session: RootShellSession? = null
    private var commandSequence = 0L

    private var previousProcStat: ProcStatSnapshot? = null
    private var previousDiskTotals: DiskIoTotals? = null
    private var previousDynamicTimeMs = 0L
    private var consecutiveDynamicFailures = 0
    private var lastMetrics: RootMetrics? = null
    private val processCpuTracker = ProcessCpuTracker()

    /** Checks the filesystem only; this does not launch su or show a prompt. */
    fun hasSuBinary(): Boolean = suBinaryProbe()

    /**
     * Opens the single root shell and verifies it with `id`. May block while
     * the user answers a root prompt, so callers must run this on an IO thread.
     * The shell stays alive for later reads; no further su prompts are needed.
     */
    fun requestAccess(): RootProbeResult {
        synchronized(probeLock) {
            if (granted) return RootProbeResult(true, suBinaryPresent = true)
            if (!hasSuBinary()) {
                granted = false
                return RootProbeResult(false, suBinaryPresent = false, detail = "no_su")
            }
            val outcome = synchronized(commandLock) {
                closeSessionLocked()
                val newSession = startSessionLocked()
                if (newSession == null) {
                    return@synchronized CommandOutcome(CommandStatus.ERROR)
                }
                session = newSession
                executeOnSessionLocked(newSession, "id", ROOT_PROMPT_TIMEOUT_MS)
            }
            val isRoot = outcome.status == CommandStatus.SUCCESS &&
                UID_ZERO.containsMatchIn(outcome.output)
            if (!isRoot) {
                synchronized(commandLock) { closeSessionLocked() }
                granted = false
                val detail = when (outcome.status) {
                    CommandStatus.TIMEOUT -> "timeout"
                    CommandStatus.EOF -> "denied"
                    CommandStatus.ERROR -> "su_error"
                    CommandStatus.SUCCESS -> "not_root"
                }
                return RootProbeResult(false, suBinaryPresent = true, detail = detail)
            }
            // Reset state BEFORE making root visible to the sampler, and never
            // hold commandLock while taking dynamicLock (avoid lock inversion).
            synchronized(dynamicLock) {
                resetDynamicStateLocked()
                lastMetrics = null
            }
            synchronized(processLock) { processCpuTracker.reset() }
            granted = true
            return RootProbeResult(true, suBinaryPresent = true)
        }
    }

    /** Rebases /proc/stat and disk counters after a pause or foreground resume. */
    fun resetBaselines() {
        synchronized(dynamicLock) {
            resetDynamicStateLocked()
            lastMetrics = null
        }
        synchronized(processLock) { processCpuTracker.reset() }
        if (!granted) return
        val raw = readDynamicSections() ?: return
        val procStat = readProcStat(raw.procStat)
        val diskTotals = raw.diskStats?.let(DiskStatsParser::parse)
        synchronized(dynamicLock) {
            previousProcStat = procStat
            previousDiskTotals = diskTotals
            previousDynamicTimeMs = SystemClock.elapsedRealtime()
        }
    }

    /**
     * Returns one root-backed sample. A transient failure (first or second in a
     * row) reuses the last good metrics instead of briefly dropping back to the
     * unprivileged UI. Three consecutive failures release root mode cleanly so
     * the user can retry from the settings/device page.
     */
    fun collectDynamic(): RootMetrics? {
        synchronized(dynamicLock) {
            if (!granted) return null
            val raw = readDynamicSections()
            if (raw == null) {
                consecutiveDynamicFailures++
                if (consecutiveDynamicFailures >= MAX_DYNAMIC_FAILURES) {
                    granted = false
                    synchronized(processLock) { processCpuTracker.reset() }
                    return null
                }
                // Never drop out of root mode for a single missed command.
                // Even before the first good reading, return an empty root
                // snapshot so the UI shows "—" rather than flashing normal mode.
                return lastMetrics ?: EMPTY_ROOT_METRICS
            }
            consecutiveDynamicFailures = 0

            val nowMs = SystemClock.elapsedRealtime()
            val previousTime = previousDynamicTimeMs
            val elapsedMs = if (previousTime > 0L) (nowMs - previousTime).coerceAtLeast(1L) else 0L
            val currentProcStat = readProcStat(raw.procStat)
            val currentDiskTotals = raw.diskStats?.let(DiskStatsParser::parse)

            val totalUsage = ProcStatParser.usage(
                previous = previousProcStat?.total,
                current = currentProcStat?.total,
            )
            val coreIndices = buildSet {
                addAll(previousProcStat?.cores?.keys.orEmpty())
                addAll(currentProcStat?.cores?.keys.orEmpty())
            }
            val coreUsage = coreIndices.mapNotNull { index ->
                ProcStatParser.usage(
                    previous = previousProcStat?.cores?.get(index),
                    current = currentProcStat?.cores?.get(index),
                )?.let { index to it }
            }.toMap()

            val readRate = if (elapsedMs > 0L) {
                rateBetween(
                    previous = previousDiskTotals?.readBytes,
                    current = currentDiskTotals?.readBytes,
                    elapsedMs = elapsedMs,
                )
            } else {
                null
            }
            val writeRate = if (elapsedMs > 0L) {
                rateBetween(
                    previous = previousDiskTotals?.writeBytes,
                    current = currentDiskTotals?.writeBytes,
                    elapsedMs = elapsedMs,
                )
            } else {
                null
            }

            val zones = ThermalZoneParser.parse(raw.thermal.orEmpty())
            val frequencies = parseFrequencies(raw.frequencies.orEmpty())
            val metrics = RootMetrics(
                cpuUsagePercent = totalUsage,
                coreUsage = coreUsage,
                loadAverage = parseLoadAverage(raw.loadAverage),
                memInfo = raw.memInfo?.let(MemInfoParser::parse),
                diskReadBytesPerSec = readRate,
                diskWriteBytesPerSec = writeRate,
                coreFrequencies = frequencies,
                thermalZones = zones,
            )

            if (currentProcStat?.total != null) previousProcStat = currentProcStat
            if (currentDiskTotals != null) previousDiskTotals = currentDiskTotals
            previousDynamicTimeMs = nowMs
            lastMetrics = metrics
            return metrics
        }
    }

    /** Enumerates processes on the same persistent shell (never a new `su`). */
    fun collectProcesses(): RootProcessSnapshot? {
        synchronized(processLock) {
            if (!granted) return null
            val outcome = runAuthorizedCommand(PROCESS_SCRIPT, PROCESS_TIMEOUT_MS)
            if (outcome.status != CommandStatus.SUCCESS) return null
            var parsed = RootProcessParser.parse(outcome.output)
            if (parsed == null) {
                // Very old toybox builds may lack `ps -o PID,UID,RSS,NAME`.
                // Only use the slow fallback if the fast script actually ran
                // to completion; a timed-out/partial scan must not trigger a
                // second long scan that would block sampling.
                if (!outcome.output.contains(PROCESS_DONE_MARK)) return null
                val fallback = runAuthorizedCommand(PROCESS_SCRIPT_LEGACY, PROCESS_LEGACY_TIMEOUT_MS)
                if (fallback.status != CommandStatus.SUCCESS) return null
                parsed = RootProcessParser.parse(fallback.output) ?: return null
            }
            val samples = processCpuTracker.calculate(parsed)
            return RootProcessSnapshot(
                totalCount = samples.size,
                processes = samples,
                updatedAtMs = System.currentTimeMillis(),
            )
        }
    }

    fun resetProcessTracker() {
        synchronized(processLock) { processCpuTracker.reset() }
    }

    /** Destroys the persistent shell when the ViewModel is cleared. */
    fun close() {
        synchronized(commandLock) {
            closeSessionLocked()
        }
        granted = false
    }

    private fun resetDynamicStateLocked() {
        previousProcStat = null
        previousDiskTotals = null
        previousDynamicTimeMs = 0L
        consecutiveDynamicFailures = 0
    }

    private fun readDynamicSections(): RawDynamicSections? {
        val outcome = runAuthorizedCommand(DYNAMIC_SCRIPT, DYNAMIC_TIMEOUT_MS)
        if (outcome.status != CommandStatus.SUCCESS) return null
        val output = outcome.output
        if (!output.contains(MARK_END)) return null
        val sections = RawDynamicSections(
            procStat = section(output, MARK_STAT, MARK_LOAD),
            loadAverage = section(output, MARK_LOAD, MARK_MEM),
            memInfo = section(output, MARK_MEM, MARK_DISK),
            diskStats = section(output, MARK_DISK, MARK_THERM),
            thermal = section(output, MARK_THERM, MARK_FREQ),
            frequencies = section(output, MARK_FREQ, MARK_END),
        )
        val anyData = sections.procStat != null || sections.memInfo != null ||
            sections.diskStats != null || sections.frequencies != null
        return if (anyData) sections else null
    }

    private fun runAuthorizedCommand(script: String, timeoutMs: Long): CommandOutcome {
        synchronized(commandLock) {
            if (!granted) return CommandOutcome(CommandStatus.EOF)
            // Never start another su here. A dead persistent shell must fall
            // back (and wait for an explicit user retry), not spawn a prompt.
            val activeSession = session?.takeIf { it.isAlive }
                ?: return CommandOutcome(CommandStatus.EOF)
            // Run the payload in a child shell guarded by toybox `timeout`.
            // If a sysfs node or ps ever hangs, the child is killed and the
            // persistent root shell prints the end marker and keeps living;
            // only that one sample is discarded. This is what prevents a slow
            // command from tearing down root access and forcing a new grant.
            val shellTimeoutMs = (timeoutMs - SHELL_TIMEOUT_MARGIN_MS).coerceAtLeast(1_000L)
            return executeOnSessionLocked(activeSession, script, timeoutMs, shellTimeoutMs)
        }
    }

    /**
     * Sends one marker-framed script to the existing root shell and collects
     * output until its unique end marker. The caller must hold [commandLock].
     */
    private fun executeOnSessionLocked(
        activeSession: RootShellSession,
        script: String,
        timeoutMs: Long,
        shellTimeoutMs: Long? = null,
    ): CommandOutcome {
        val token = "PF${SystemClock.elapsedRealtime()}X${++commandSequence}"
        val begin = "@@$token-BEGIN@@"
        val end = "@@$token-END@@"
        try {
            activeSession.writer.write("echo '$begin'\n")
            if (shellTimeoutMs != null) {
                val seconds = (shellTimeoutMs / 1_000L).coerceAtLeast(1L)
                val terminator = "PF_${token}_SCRIPT_EOF"
                // Prefer a direct timeout link; some Android builds omit the
                // symlink while keeping the toybox applet. If neither exists,
                // still run the script rather than losing all root data.
                activeSession.writer.write("PF_TO=\"\"\n")
                activeSession.writer.write(
                    "if command -v timeout >/dev/null 2>&1; then PF_TO=timeout; " +
                        "elif command -v toybox >/dev/null 2>&1; then PF_TO=\"toybox timeout\"; fi\n",
                )
                activeSession.writer.write(
                    "pf_run() { if [ -n \"\$PF_TO\" ]; then \$PF_TO \"\$1\" /system/bin/sh; " +
                        "else /system/bin/sh; fi; }\n",
                )
                activeSession.writer.write("pf_run $seconds <<'$terminator'\n")
                activeSession.writer.write(script)
                if (!script.endsWith("\n")) activeSession.writer.write("\n")
                activeSession.writer.write("$terminator\n")
            } else {
                activeSession.writer.write(script)
                if (!script.endsWith("\n")) activeSession.writer.write("\n")
            }
            activeSession.writer.write("printf '\\n%s\\n' '$end'\n")
            activeSession.writer.flush()
        } catch (_: Exception) {
            closeSessionLocked()
            return CommandOutcome(CommandStatus.EOF)
        }

        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        val output = StringBuilder()
        var started = false
        try {
            while (true) {
                val remaining = deadline - SystemClock.elapsedRealtime()
                if (remaining <= 0L) {
                    closeSessionLocked()
                    return CommandOutcome(CommandStatus.TIMEOUT)
                }
                val line = activeSession.lines.poll(remaining, TimeUnit.MILLISECONDS)
                if (line == null) {
                    closeSessionLocked()
                    return CommandOutcome(CommandStatus.TIMEOUT)
                }
                if (line.eof) {
                    closeSessionLocked()
                    return CommandOutcome(CommandStatus.EOF)
                }
                val text = line.text ?: continue
                if (!started) {
                    if (text.trim() == begin) started = true
                    continue
                }
                if (text.trim() == end) {
                    return CommandOutcome(CommandStatus.SUCCESS, output.toString())
                }
                output.append(text).append('\n')
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            closeSessionLocked()
            return CommandOutcome(CommandStatus.TIMEOUT)
        } catch (_: Exception) {
            closeSessionLocked()
            return CommandOutcome(CommandStatus.ERROR)
        }
    }

    /** Starts an interactive root shell (no command argument) once per grant. */
    private fun startSessionLocked(): RootShellSession? {
        val process = try {
            shellStarter()
        } catch (_: Exception) {
            return null
        }
        val writer = try {
            BufferedWriter(OutputStreamWriter(process.outputStream, Charsets.UTF_8))
        } catch (_: Exception) {
            runCatching { process.destroyForcibly() }
            return null
        }
        val lines = LinkedBlockingQueue<ShellLine>()
        val readerThread = Thread({
            try {
                process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        lines.put(ShellLine(line))
                    }
                }
            } catch (_: Exception) {
                // The stream closes when the shell is destroyed or exits.
            } finally {
                lines.offer(ShellLine(null, eof = true))
            }
        }, "perfmon-root-reader").apply {
            isDaemon = true
            start()
        }
        return RootShellSession(
            process = process,
            writer = writer,
            lines = lines,
            readerThread = readerThread,
        )
    }

    /** Caller must hold [commandLock]. */
    private fun closeSessionLocked() {
        val activeSession = session
        session = null
        if (activeSession == null) return
        runCatching { activeSession.writer.close() }
        runCatching { activeSession.process.destroy() }
        runCatching { activeSession.readerThread.join(150) }
        runCatching { activeSession.process.destroyForcibly() }
    }

    private fun readProcStat(text: String?): ProcStatSnapshot? =
        text?.takeIf { it.isNotBlank() }?.let(ProcStatParser::parse)

    private fun rateBetween(previous: Long?, current: Long?, elapsedMs: Long): Long? {
        if (previous == null || current == null || elapsedMs <= 0L) return null
        if (current < previous) return 0L
        return ((current - previous).toDouble() * 1000.0 / elapsedMs)
            .toLong()
            .coerceAtLeast(0L)
    }

    private fun parseFrequencies(text: String): Map<Int, RootCoreFrequency> {
        val result = linkedMapOf<Int, RootCoreFrequency>()
        for (rawLine in text.lineSequence()) {
            val columns = rawLine.trim().split('|', limit = 3)
            if (columns.size < 3) continue
            val index = columns[0].toIntOrNull()?.takeIf { it >= 0 } ?: continue
            val current = columns[1].trim().toIntOrNull()?.takeIf { it > 0 }
            val maximum = columns[2].trim().toIntOrNull()?.takeIf { it > 0 }
            if (current != null || maximum != null) {
                result[index] = RootCoreFrequency(currentKhz = current, maxKhz = maximum)
            }
        }
        return result
    }

    private fun section(text: String, startMarker: String, endMarker: String): String? {
        val start = text.indexOf(startMarker)
        if (start < 0) return null
        val contentStart = start + startMarker.length
        val end = text.indexOf(endMarker, contentStart)
        if (end < 0) return null
        return text.substring(contentStart, end).trim('\r', '\n').takeIf { it.isNotBlank() }
    }

    private companion object {
        val UID_ZERO = Regex("(^|\\s)uid=0(\\s|\\()")
        const val ROOT_PROMPT_TIMEOUT_MS = 30_000L
        // These commands run inside an already-authorized shell (no su startup
        // latency). Keep generous margins to never kill the shell on a slow
        // device just because a single read took slightly longer.
        const val SHELL_TIMEOUT_MARGIN_MS = 2_000L
        const val DYNAMIC_TIMEOUT_MS = 10_000L
        const val PROCESS_TIMEOUT_MS = 14_000L
        const val PROCESS_LEGACY_TIMEOUT_MS = 24_000L
        const val MAX_DYNAMIC_FAILURES = 3
        val EMPTY_ROOT_METRICS = RootMetrics(
            cpuUsagePercent = null,
            coreUsage = emptyMap(),
            loadAverage = null,
            memInfo = null,
            diskReadBytesPerSec = null,
            diskWriteBytesPerSec = null,
            coreFrequencies = emptyMap(),
            thermalZones = emptyList(),
        )

        fun detectSuBinary(): Boolean {
            val knownPaths = listOf(
                "/system/bin/su",
                "/system/xbin/su",
                "/sbin/su",
                "/su/bin/su",
                "/data/adb/magisk/su",
                "/data/adb/ksu/bin/su",
                "/data/adb/ap/bin/su",
            )
            if (knownPaths.any { path -> runCatching { File(path).exists() }.getOrDefault(false) }) {
                return true
            }
            return System.getenv("PATH").orEmpty()
                .split(File.pathSeparator)
                .asSequence()
                .filter { it.isNotBlank() }
                .any { directory ->
                    runCatching { File(directory, "su").exists() }.getOrDefault(false)
                }
        }

        const val MARK_STAT = "@@PF_STAT@@"
        const val MARK_LOAD = "@@PF_LOAD@@"
        const val MARK_MEM = "@@PF_MEM@@"
        const val MARK_DISK = "@@PF_DISK@@"
        const val MARK_THERM = "@@PF_THERM@@"
        const val MARK_FREQ = "@@PF_FREQ@@"
        const val MARK_END = "@@PF_END@@"
        const val PROCESS_DONE_MARK = "#PF_PROC_DONE"

        val DYNAMIC_SCRIPT = """
            echo '$MARK_STAT'
            cat /proc/stat 2>/dev/null
            echo '$MARK_LOAD'
            cat /proc/loadavg 2>/dev/null
            echo '$MARK_MEM'
            cat /proc/meminfo 2>/dev/null
            echo '$MARK_DISK'
            cat /proc/diskstats 2>/dev/null
            echo '$MARK_THERM'
            for z in /sys/class/thermal/thermal_zone*; do
              [ -r "${'$'}z/temp" ] || continue
              t=
              [ -r "${'$'}z/type" ] && IFS= read -r t < "${'$'}z/type"
              v=
              IFS= read -r v < "${'$'}z/temp" 2>/dev/null || continue
              echo "${'$'}{z##*/}|${'$'}t|${'$'}v"
            done 2>/dev/null
            echo '$MARK_FREQ'
            for c in /sys/devices/system/cpu/cpu[0-9]*; do
              [ -d "${'$'}c" ] || continue
              i=${'$'}{c##*/cpu}
              f=
              [ -r "${'$'}c/cpufreq/scaling_cur_freq" ] && IFS= read -r f < "${'$'}c/cpufreq/scaling_cur_freq"
              [ -n "${'$'}f" ] || [ ! -r "${'$'}c/cpufreq/cpuinfo_cur_freq" ] || IFS= read -r f < "${'$'}c/cpufreq/cpuinfo_cur_freq"
              m=
              [ -r "${'$'}c/cpufreq/cpuinfo_max_freq" ] && IFS= read -r m < "${'$'}c/cpufreq/cpuinfo_max_freq"
              [ -n "${'$'}m" ] || [ ! -r "${'$'}c/cpufreq/scaling_max_freq" ] || IFS= read -r m < "${'$'}c/cpufreq/scaling_max_freq"
              echo "${'$'}i|${'$'}f|${'$'}m"
            done 2>/dev/null
            echo '$MARK_END'
        """.trimIndent()

        /**
         * Fast path: one `ps` process reads /proc for every process; only the
         * CPU tick line is then read by the shell builtin (no per-process
         * forks). The previous script forked cat/tr hundreds of times and
         * regularly exceeded the old 10 s timeout, killing the whole root
         * shell and forcing another Magisk authorization. RSS is reported by
         * toybox ps in KB (resident pages x 4) and UID is numeric.
         */
        val PROCESS_SCRIPT = """
            first=
            IFS= read -r first < /proc/stat 2>/dev/null
            printf '#STAT %s\n' "${'$'}first"
            PSCMD=
            if command -v timeout >/dev/null 2>&1; then PSCMD="timeout 3"
            elif command -v toybox >/dev/null 2>&1; then PSCMD="toybox timeout 3"; fi
            psout=
            if [ -n "${'$'}PSCMD" ]; then
              psout=${'$'}(${'$'}PSCMD ps -A -o PID,UID,RSS,NAME 2>/dev/null)
            else
              psout=${'$'}(ps -A -o PID,UID,RSS,NAME 2>/dev/null)
            fi
            printf '%s\n' "${'$'}psout" | while read -r pid uid rss name; do
              case "${'$'}pid" in
                ''|*[!0-9]*) continue ;;
              esac
              [ -r "/proc/${'$'}pid/stat" ] || continue
              statline=
              IFS= read -r statline < "/proc/${'$'}pid/stat" 2>/dev/null || continue
              printf '%s\t%s\t%s\t%s\t%s\n' "${'$'}pid" "${'$'}name" "${'$'}rss" "${'$'}uid" "${'$'}statline"
            done
            echo '$PROCESS_DONE_MARK'
        """.trimIndent()

        /** Fallback for ancient toybox builds without the selected ps fields. */
        val PROCESS_SCRIPT_LEGACY = """
            echo "#STAT ${'$'}(head -n 1 /proc/stat 2>/dev/null)"
            for d in /proc/[0-9]*; do
              p=${'$'}{d##*/}
              [ -r "${'$'}d/stat" ] || continue
              s=${'$'}(cat "${'$'}d/stat" 2>/dev/null) || continue
              [ -r "${'$'}d/status" ] || continue
              rss=0
              uid=0
              while read -r line; do
                case "${'$'}line" in
                  VmRSS:*) set -- ${'$'}line; rss=${'$'}2 ;;
                  Uid:*) set -- ${'$'}line; uid=${'$'}2 ;;
                esac
              done < "${'$'}d/status" 2>/dev/null
              cmd=${'$'}(tr '\0' ' ' < "${'$'}d/cmdline" 2>/dev/null)
              name=${'$'}{cmd%% *}
              [ -n "${'$'}name" ] || name=${'$'}(cat "${'$'}d/comm" 2>/dev/null)
              printf '%s\t%s\t%s\t%s\t%s\n' "${'$'}p" "${'$'}{name:-?}" "${'$'}{rss:-0}" "${'$'}uid" "${'$'}s"
            done 2>/dev/null
        """.trimIndent()
    }
}
