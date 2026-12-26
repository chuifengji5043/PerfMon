package com.perfmon.monitor.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the shell scripts sent to the persistent root shell. They contain
 * Kotlin interpolations for markers and shell `${'$'}` escapes, so a compile-time
 * typo could otherwise only be caught on a rooted device.
 */
class RootScriptsTest {
    private fun companionField(name: String): String {
        val field = RootController::class.java.getDeclaredField(name)
        field.isAccessible = true
        return field.get(null) as String
    }

    @Test
    fun dynamicScriptLooksLikeAValidShellProgram() {
        val script = companionField("DYNAMIC_SCRIPT")
        assertNotNull(script)
        assertTrue(script.contains("echo '@@PF_STAT@@'"))
        assertTrue(script.contains("cat /proc/stat 2>/dev/null"))
        assertTrue(script.contains("cat /proc/diskstats 2>/dev/null"))
        assertTrue(script.contains("[ -r \"\$z/temp\" ] || continue"))
        assertTrue(script.contains("i=\${c##*/cpu}"))
        assertTrue(script.contains("scaling_cur_freq"))
        assertTrue(script.contains("cpuinfo_max_freq"))
        assertTrue(script.contains("IFS= read -r f < \"\$c/cpufreq/scaling_cur_freq\""))
        assertTrue(script.contains("IFS= read -r v < \"\$z/temp\""))
        assertTrue(script.contains("[ -r \"\$z/type\" ] && IFS= read -r t < \"\$z/type\""))
        assertTrue(script.trimEnd().endsWith("echo '@@PF_END@@'"))
        assertFalse(script.contains("\${'$'}"))
    }

    @Test
    fun fastProcessScriptUsesOnePsCallPlusBuiltinStatReads() {
        val script = companionField("PROCESS_SCRIPT")
        assertTrue(script.contains("PSCMD=\"timeout 3\""))
        assertTrue(script.contains("PSCMD=\"toybox timeout 3\""))
        assertTrue(script.contains("psout=\$(\$PSCMD ps -A -o PID,UID,RSS,NAME 2>/dev/null)"))
        assertTrue(script.contains("printf '%s\\n' \"\$psout\" | while read -r pid uid rss name"))
        assertTrue(script.contains("echo '#PF_PROC_DONE'"))
        assertTrue(script.contains("while read -r pid uid rss name"))
        assertTrue(script.contains("case \"\$pid\" in"))
        assertTrue(script.contains("IFS= read -r statline < \"/proc/\$pid/stat\""))
        assertTrue(script.contains("printf '%s\\t%s\\t%s\\t%s\\t%s\\n'"))
        // The old slow loop forked cat/tr/status for every process and caused
        // the process scan to exceed the timeout and kill the root shell.
        assertFalse(script.contains("tr '\\0' ' '"))
        assertFalse(script.contains("VmRSS:"))
        assertFalse(script.contains("\${'$'}"))
    }

    @Test
    fun legacyProcessFallbackScriptRemainsCorrect() {
        val script = companionField("PROCESS_SCRIPT_LEGACY")
        assertTrue(script.contains("echo \"#STAT \$(head -n 1 /proc/stat 2>/dev/null)\""))
        assertTrue(script.contains("case \"\$line\" in"))
        assertTrue(script.contains("VmRSS:*) set -- \$line; rss=\$2 ;;"))
        assertTrue(script.contains("tr '\\0' ' ' < \"\$d/cmdline\""))
        assertTrue(script.contains("printf '%s\\t%s\\t%s\\t%s\\t%s\\n'"))
        assertFalse(script.contains("\${'$'}"))
    }
}
