package com.bennyhuo.kotlin.compiletesting.extensions

import com.bennyhuo.kotlin.compiletesting.extensions.module.COMPILER_OUTPUT_LEVEL_ERROR
import com.bennyhuo.kotlin.compiletesting.extensions.module.COMPILER_OUTPUT_LEVEL_INFO
import com.bennyhuo.kotlin.compiletesting.extensions.module.COMPILER_OUTPUT_LEVEL_WARN
import com.bennyhuo.kotlin.compiletesting.extensions.module.CompilerOutput
import com.bennyhuo.kotlin.compiletesting.extensions.module.CompilerOutputLine
import com.bennyhuo.kotlin.compiletesting.extensions.module.parseOutput
import com.bennyhuo.kotlin.compiletesting.extensions.result.ResultCollector
import com.tschuchort.compiletesting.KotlinCompilation
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@OptIn(ExperimentalCompilerApi::class)
class CompilerOutputAndResultTest {

    @Test
    fun compilerOutputFiltersBySeverityLevel() {
        val raw = """
            i: file:///src/A.kt:1:2 info msg
            w: file:///src/A.kt:3:4 warn msg
            e: file:///src/A.kt:5:6 error msg
        """.trimIndent()

        val output = CompilerOutput(KotlinCompilation.ExitCode.COMPILATION_ERROR, raw.parseOutput().toList())
        assertEquals(3, output.infos().outputs.size)
        assertEquals(2, output.warns().outputs.size)
        assertEquals(1, output.errors().outputs.size)

        assertEquals(
            "COMPILATION_ERROR\ne: A.kt: (5, 6): error msg",
            output.errors().toString()
        )
        assertEquals(
            "OK",
            CompilerOutput(KotlinCompilation.ExitCode.OK, emptyList()).toString()
        )
    }

    @Test
    fun compilerOutputLineLevelMappingHandlesUnknownSeverity() {
        assertEquals(COMPILER_OUTPUT_LEVEL_INFO, CompilerOutputLine("i", "/a/B.kt", 1, 2, "m").levelInt)
        assertEquals(COMPILER_OUTPUT_LEVEL_WARN, CompilerOutputLine("w", "/a/B.kt", 1, 2, "m").levelInt)
        assertEquals(COMPILER_OUTPUT_LEVEL_ERROR, CompilerOutputLine("e", "/a/B.kt", 1, 2, "m").levelInt)
        assertEquals(COMPILER_OUTPUT_LEVEL_INFO, CompilerOutputLine("x", "/a/B.kt", 1, 2, "m").levelInt)
    }

    @Test
    fun resultCollectorHonorsIgnoreTrailingSpacesFlag() {
        val tolerant = ResultCollector()
        tolerant.collectModule("m")
        tolerant.collectFile("A.kt")
        tolerant.collect("line1\nline2", "line1   \r\nline2\t")
        tolerant.apply(ignoreTrailingSpaces = true)

        val strict = ResultCollector()
        strict.collect("line1", "line1   ")
        assertFailsWith<AssertionError> {
            strict.apply(ignoreTrailingSpaces = false)
        }
    }
}
