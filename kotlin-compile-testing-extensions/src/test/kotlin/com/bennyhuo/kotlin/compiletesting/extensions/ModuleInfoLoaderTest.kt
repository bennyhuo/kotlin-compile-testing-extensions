package com.bennyhuo.kotlin.compiletesting.extensions

import com.bennyhuo.kotlin.compiletesting.extensions.source.TextBasedModuleInfoLoader
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ModuleInfoLoaderTest {

    @Test
    fun loadsDefaultModuleAndDefaultFileWhenHeadersOmitted() {
        val text = """
            Leading header comment ignored before SOURCE marker
            // SOURCE
            fun hello() = "world"
            // EXPECT
            world
        """.trimIndent()

        val loader = TextBasedModuleInfoLoader(text)
        val sources = loader.loadSourceModuleInfos().toList()
        val expects = loader.loadExpectModuleInfos().toList()

        assertEquals(1, sources.size)
        assertEquals("default-module", sources[0].name)
        assertEquals(1, sources[0].sourceFileInfos.size)
        assertEquals("DefaultFile.kt", sources[0].sourceFileInfos[0].fileName)
        assertEquals("fun hello() = \"world\"", sources[0].sourceFileInfos[0].content)

        assertEquals(1, expects.size)
        assertEquals("default-module", expects[0].name)
        assertEquals(1, expects[0].sourceFileInfos.size)
        assertEquals("DefaultFile.kt", expects[0].sourceFileInfos[0].fileName)
        assertEquals("world", expects[0].sourceFileInfos[0].content)
    }

    @Test
    fun loadsMultiModuleWithDependenciesAndDirectives() {
        val text = """
            // SOURCE
            // MODULE: lib
            // FILE: Lib.kt
            fun greet() = "hi"
            // MODULE: app / lib
            // KSP: com.example.KspA, com.example.KspB
            // KSP_ARGS: mode=strict, debug=true
            // KAPT: com.example.KaptA
            // KAPT_ARGS: pkg=com.example
            // ARGS: shared=yes
            // KCP: com.example.KcpRegistrar
            // KCP_LEGACY: com.example.LegacyRegistrar
            // FILE: Main.kt [MainKt#main]
            // ENTRY: MainKt#run(hello, 42, true)
            fun main() { println(greet()) }
            // EXPECT
            // MODULE: app
            // FILE: MainKt.main.stdout
            hi
            // FILE: MainKt.run.stdout
            hello 42 true
        """.trimIndent()

        val loader = TextBasedModuleInfoLoader(text)
        val sources = loader.loadSourceModuleInfos().toList()
        assertEquals(2, sources.size)

        val lib = sources[0]
        assertEquals("lib", lib.name)
        assertTrue(lib.dependencies.isEmpty())
        assertEquals(listOf("Lib.kt"), lib.sourceFileInfos.map { it.fileName })

        val app = sources[1]
        assertEquals("app", app.name)
        assertEquals(listOf("lib"), app.dependencies)
        assertEquals(listOf("com.example.KspA", "com.example.KspB"), app.symbolProcessorProviders)
        assertEquals(mapOf("mode" to "strict", "debug" to "true", "shared" to "yes"), app.kspArgs)
        assertEquals(listOf("com.example.KaptA"), app.annotationProcessors)
        assertEquals(mapOf("pkg" to "com.example", "shared" to "yes"), app.kaptArgs)
        assertEquals(listOf("com.example.KcpRegistrar"), app.compilerPluginRegistrars)
        assertEquals(listOf("com.example.LegacyRegistrar"), app.componentRegistrars)
        assertEquals(2, app.entries.size)
        assertEquals("MainKt", app.entries[0].className)
        assertEquals("main", app.entries[0].functionName)
        assertTrue(app.entries[0].args.isEmpty())
        assertEquals("MainKt", app.entries[1].className)
        assertEquals("run", app.entries[1].functionName)
        assertEquals(listOf("hello", "42", "true"), app.entries[1].args)

        val expects = loader.loadExpectModuleInfos().toList()
        assertEquals(1, expects.size)
        assertEquals("app", expects[0].name)
        assertEquals(listOf("MainKt.main.stdout", "MainKt.run.stdout"), expects[0].sourceFileInfos.map { it.fileName })
        assertEquals("hi", expects[0].sourceFileInfos[0].content)
        assertEquals("hello 42 true", expects[0].sourceFileInfos[1].content)
    }

    @Test
    fun rejectsInvalidEntryFormat() {
        val missingSeparator = TextBasedModuleInfoLoader(
            """
            // SOURCE
            // FILE: Main.kt
            // ENTRY: MainKtWithoutHash
            fun main() {}
            """.trimIndent()
        )
        assertFailsWith<IllegalStateException> {
            missingSeparator.loadSourceModuleInfos()
        }

        val unclosedArgs = TextBasedModuleInfoLoader(
            """
            // SOURCE
            // FILE: Main.kt
            // ENTRY: MainKt#run(1, 2
            fun main() {}
            """.trimIndent()
        )
        assertFailsWith<IllegalStateException> {
            unclosedArgs.loadSourceModuleInfos()
        }
    }
}
