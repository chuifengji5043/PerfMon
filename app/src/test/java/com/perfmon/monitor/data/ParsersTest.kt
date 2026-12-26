package com.perfmon.monitor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsersTest {
    @Test
    fun procStatComputesUsageIncludingIowaitAsIdle() {
        val previous = ProcStatParser.parse(
            """
            cpu  100 0 100 800 0 0 0 0 0 0
            cpu0 50 0 50 400 0 0 0 0 0 0
            cpu1 50 0 50 400 0 0 0 0 0 0
            intr 12345
            """.trimIndent(),
        )
        val current = ProcStatParser.parse(
            """
            cpu  150 0 120 900 30 0 0 0 0 0
            cpu0 70 0 60 430 15 0 0 0 0 0
            cpu1 80 0 60 470 15 0 0 0 0 0
            """.trimIndent(),
        )
        assertNotNull(previous)
        assertNotNull(current)
        assertEquals(35f, ProcStatParser.usage(previous!!.total, current!!.total)!!, 0.001f)
        assertEquals(2, current.cores.size)
        assertEquals(
            40f,
            ProcStatParser.usage(previous.cores[0], current.cores[0])!!,
            0.001f,
        )
    }

    @Test
    fun procStatRejectsMissingOrZeroDelta() {
        val parsed = ProcStatParser.parse("cpu 10 20 30 40 0 0 0 0 0 0")
        assertNotNull(parsed)
        assertNull(ProcStatParser.usage(parsed!!.total, parsed.total))
        assertNull(ProcStatParser.usage(null, parsed.total))
        assertNull(ProcStatParser.parse("not a proc file"))
    }

    @Test
    fun procStatClampsNegativeBusyTimeAndSkipsGuestDoubleCount() {
        val previous = CpuTimes(total = 1_000, idle = 500)
        val current = CpuTimes(total = 1_100, idle = 1_100)
        assertEquals(0f, ProcStatParser.usage(previous, current)!!, 0.001f)

        val parsed = ProcStatParser.parse("cpu 100 0 100 800 0 0 0 0 999 888")
        assertEquals(1_000L, parsed!!.total!!.total)
        assertEquals(800L, parsed.total!!.idle)
    }

    @Test
    fun memInfoParsesCacheSwapAndAvailable() {
        val parsed = MemInfoParser.parse(
            """
            MemTotal:        8000000 kB
            MemFree:         2000000 kB
            MemAvailable:    4000000 kB
            Buffers:          100000 kB
            Cached:          1500000 kB
            SwapCached:        50000 kB
            SwapTotal:       2000000 kB
            SwapFree:        1500000 kB
            Shmem:             100000 kB
            SReclaimable:      200000 kB
            """.trimIndent(),
        )!!
        assertEquals(8_000_000L * 1024, parsed.totalBytes)
        assertEquals(4_000_000L * 1024, parsed.availableBytes)
        assertEquals((100_000L + 1_500_000L + 200_000L - 100_000L) * 1024, parsed.cachedBytes)
        assertEquals(2_000_000L * 1024, parsed.swapTotalBytes)
        assertEquals(500_000L * 1024, parsed.swapUsedBytes)
    }

    @Test
    fun memInfoFallsBackToFreeBuffersCachedWithoutMemAvailable() {
        val parsed = MemInfoParser.parse(
            """
            MemTotal: 4000 kB
            MemFree: 1000 kB
            Buffers: 200 kB
            Cached: 800 kB
            """.trimIndent(),
        )!!
        assertEquals(2000L * 1024, parsed.availableBytes)
        assertEquals(1000L * 1024, parsed.cachedBytes)
        assertNull(parsed.swapTotalBytes)
        assertNull(MemInfoParser.parse("garbage"))
    }

    @Test
    fun cpuInfoPrefersMeaningfulNames() {
        val arm = CpuInfoParser.parse(
            """
            processor : 0
            Processor : AArch64 Processor rev 14 (aarch64)
            Hardware : Qualcomm Technologies, Inc SM8550
            """.trimIndent(),
        )
        assertEquals("Qualcomm Technologies, Inc SM8550", arm.hardware)
        assertNull(arm.modelName)
        assertNull(arm.processor)

        val x86 = CpuInfoParser.parse(
            """
            processor : 0
            model name : Intel(R) Core(TM) i7-8700 CPU @ 3.20GHz
            """.trimIndent(),
        )
        assertEquals("Intel(R) Core(TM) i7-8700 CPU @ 3.20GHz", x86.modelName)
    }

    @Test
    fun cpuListAndLoadAverageParseCommonKernelFormats() {
        assertEquals(listOf(0, 1, 2, 3, 6, 8, 9), parseCpuList("0-3, 6, 8-9"))
        assertTrue(parseCpuList("").isEmpty())
        assertTrue(parseCpuList("bad").isEmpty())
        assertFalse(parseCpuList("0-2").isEmpty())
        assertEquals(0.42f, parseLoadAverage("0.42 0.37 0.31 1/1234 5678")!!, 0.0001f)
        assertNull(parseLoadAverage(null))
    }
}
