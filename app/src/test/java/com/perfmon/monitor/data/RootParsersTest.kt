package com.perfmon.monitor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RootParsersTest {
    @Test
    fun diskStatsSumsWholePhysicalDisksOnly() {
        val parsed = DiskStatsParser.parse(
            """
            major minor name reads merges sectors_rd ms_rd writes merges sectors_wr ms_wr
               8       0 sda  100 0 1000 5 50 0 500 7 0 0 0
               8       1 sda1 90 0 900 4 40 0 400 5 0 0 0
             179       0 mmcblk0 200 0 2000 8 60 0 700 9 0 0 0
             179       1 mmcblk0p1 190 0 1900 7 55 0 650 8 0 0 0
             253       0 dm-0 1000 0 9000 1 900 0 8000 1 0 0 0
             259       0 nvme0n1 300 0 3000 9 70 0 900 10 0 0 0
             259       1 nvme0n1p1 290 0 2900 8 65 0 850 9 0 0 0
               7       0 loop0 500 0 5000 1 500 0 5000 1 0 0 0
             254       0 zram0 500 0 5000 1 500 0 5000 1 0 0 0
            """.trimIndent(),
        )
        // 1000 + 2000 + 3000 read sectors and 500 + 700 + 900 written, all x 512.
        assertEquals(DiskIoTotals(readBytes = 6000L * 512L, writeBytes = 2100L * 512L), parsed)
        assertNull(DiskStatsParser.parse("not disk stats"))
    }

    @Test
    fun thermalParserNormalizesMillidegreesAndSortsHottestFirst() {
        val parsed = ThermalZoneParser.parse(
            """
            0|cpu-0-usr|45000
            1|soc_thermal|48200
            2|battery|31800
            3|bad|999999
            4|cpu-1-usr|44000
            """.trimIndent(),
        )
        assertEquals(4, parsed.size)
        assertEquals("Soc thermal", parsed.first().name)
        assertEquals(48.2f, parsed.first().temperatureC, 0.001f)
        assertEquals(45f, parsed.first { it.name == "Cpu-0-usr" }.temperatureC, 0.001f)
        assertEquals("Battery", parsed.last().name)
        assertTrue(ThermalZoneParser.parse("").isEmpty())
    }

    @Test
    fun processParserHandlesSpacesInCommandAndExtractsTicks() {
        val output = listOf(
            "#STAT cpu  100 0 100 800 0 0 0 0 0 0",
            "1\tinit\t512\t0\t1 (init) S 0 1 1 0 -1 4194560 100 0 0 0 5 6 0 0 20 0 1 0 100 100 0",
            "1234\tmy app\t2048\t10123\t1234 (my app) S 1 2 3 4 5 6 7 8 9 10 12 8 0 0 20 0 3 0 1700000000 1000 0",
            "noise from su",
        ).joinToString("\n")
        val parsed = RootProcessParser.parse(output)!!
        assertEquals(1000L, parsed.totalCpuTicks)
        assertEquals(2, parsed.processes.size)
        val app = parsed.processes.first { it.pid == 1234 }
        assertEquals("my app", app.name)
        assertEquals(2048L, app.rssKb)
        assertEquals(10123, app.uid)
        assertEquals(20L, app.cpuTicks)
        assertEquals(1_700_000_000L, app.startTicks)
        assertNull(RootProcessParser.parse("only noise"))
    }

    @Test
    fun cpuTrackerConvertsDelaysAndIgnoresReusedPids() {
        val tracker = ProcessCpuTracker()
        val first = tracker.calculate(
            ParsedProcessOutput(
                totalCpuTicks = 1000,
                processes = listOf(
                    RawProcessInfo(pid = 1, name = "init", rssKb = 100, uid = 0, cpuTicks = 10, startTicks = 50),
                    RawProcessInfo(pid = 2, name = "app", rssKb = 200, uid = 100, cpuTicks = 30, startTicks = 60),
                ),
            ),
        )
        assertTrue(first.all { it.cpuPercent == null })

        val second = tracker.calculate(
            ParsedProcessOutput(
                totalCpuTicks = 1100,
                processes = listOf(
                    RawProcessInfo(pid = 1, name = "init", rssKb = 100, uid = 0, cpuTicks = 20, startTicks = 50),
                    RawProcessInfo(pid = 2, name = "app", rssKb = 220, uid = 100, cpuTicks = 40, startTicks = 60),
                    RawProcessInfo(pid = 3, name = "new", rssKb = 10, uid = 0, cpuTicks = 5, startTicks = 70),
                ),
            ),
        )
        assertEquals(10f, second.first { it.pid == 1 }.cpuPercent!!, 0.001f)
        assertEquals(10f, second.first { it.pid == 2 }.cpuPercent!!, 0.001f)
        assertNull(second.first { it.pid == 3 }.cpuPercent)
        assertEquals(220L * 1024L, second.first { it.pid == 2 }.rssBytes)

        // Same PID with a different start time is a new process, not a delta.
        val third = tracker.calculate(
            ParsedProcessOutput(
                totalCpuTicks = 1300,
                processes = listOf(
                    RawProcessInfo(pid = 1, name = "init", rssKb = 100, uid = 0, cpuTicks = 100, startTicks = 999),
                ),
            ),
        )
        assertNull(third.single().cpuPercent)
    }
}
