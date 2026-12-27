package com.bennyhuo.kotlin.compiletesting.extensions

import com.bennyhuo.kotlin.compiletesting.extensions.module.COMPILER_OUTPUT_LEVEL_ERROR
import com.bennyhuo.kotlin.compiletesting.extensions.module.IR_OUTPUT_TYPE_KOTLIN_LIKE
import com.bennyhuo.kotlin.compiletesting.extensions.module.IR_OUTPUT_TYPE_KOTLIN_LIKE_JC
import com.bennyhuo.kotlin.compiletesting.extensions.module.IR_OUTPUT_TYPE_RAW
import com.bennyhuo.kotlin.compiletesting.extensions.module.KotlinModule
import com.bennyhuo.kotlin.compiletesting.extensions.module.checkResult
import com.bennyhuo.kotlin.compiletesting.extensions.source.TextBasedModuleInfoLoader
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.processing.SymbolProcessorProvider
import com.google.devtools.ksp.symbol.KSAnnotated
import com.tschuchort.compiletesting.KotlinCompilation
import org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(ExperimentalCompilerApi::class)
class KotlinModuleIntegrationTest {

    private class NoOpPluginRegistrar : CompilerPluginRegistrar() {
        override val pluginId: String = "com.bennyhuo.kotlin.compiletesting.extensions.test.NoOp"
        override val supportsK2: Boolean = true
        override fun ExtensionStorage.registerExtensions(configuration: CompilerConfiguration) = Unit
    }

    private class EchoKspProvider : SymbolProcessorProvider {
        override fun create(environment: SymbolProcessorEnvironment): SymbolProcessor {
            return object : SymbolProcessor {
                private var generated = false
                override fun process(resolver: Resolver): List<KSAnnotated> {
                    if (!generated) {
                        generated = true
                        val tag = environment.options["tag"] ?: "default"
                        environment.codeGenerator.createNewFile(
                            Dependencies.ALL_FILES,
                            "generated",
                            "GeneratedInfo"
                        ).bufferedWriter().use { writer ->
                            writer.write("package generated\n\nfun generatedTag(): String = \"$tag\"\n")
                        }
                    }
                    return emptyList()
                }
            }
        }
    }

    @Test
    fun executesMultiModuleEntriesWithTypedArguments() {
        val loader = TextBasedModuleInfoLoader(
            """
            // SOURCE
            // MODULE: lib
            // FILE: Lib.kt
            package demo
            fun formatValues(
                b: Boolean,
                c: Char,
                s: Short,
                i: Int,
                l: Long,
                f: Float,
                d: Double,
                str: String?,
                nullable: String?
            ): String = "${'$'}b|${'$'}c|${'$'}s|${'$'}i|${'$'}l|${'$'}f|${'$'}d|${'$'}str|${'$'}nullable"

            // MODULE: app / lib
            // FILE: App.kt [AppKt#main]
            // ENTRY: AppKt#runTyped(true, Z, 7, 42, 1000, 1.5, 2.25, hello, null)
            import demo.formatValues

            fun main() {
                println("hello from app")
            }

            fun runTyped(
                b: Boolean,
                c: Char,
                s: Short,
                i: Int,
                l: Long,
                f: Float,
                d: Double,
                str: String?,
                nullable: String?
            ) {
                println(formatValues(b, c, s, i, l, f, d, str, nullable))
            }

            // EXPECT
            // MODULE: app
            // FILE: AppKt.main.stdout
            hello from app
            // FILE: AppKt.runTyped.stdout
            true|Z|7|42|1000|1.5|2.25|hello|null
            """.trimIndent()
        )

        val modules = loader.loadSourceModuleInfos().map { KotlinModule(it) }
        modules.checkResult(
            loader.loadExpectModuleInfos(),
            checkExitCode = true,
            executeEntries = true
        )
    }

    @Test
    fun checksCompilationErrorsAndCompilerOutput() {
        val loader = TextBasedModuleInfoLoader(
            """
            // SOURCE
            // FILE: Broken.kt
            fun main() {
                val x: Int = "not an int"
            }
            // EXPECT
            // FILE: compiles.log
            COMPILATION_ERROR
            e: Broken.kt: (2, 16): Initializer type mismatch: expected 'Int', actual 'String'.
            """.trimIndent()
        )

        val modules = loader.loadSourceModuleInfos().map { KotlinModule(it) }
        modules.checkResult(
            loader.loadExpectModuleInfos(),
            checkExitCode = true,
            exitCode = KotlinCompilation.ExitCode.COMPILATION_ERROR,
            checkCompilerOutput = true,
            compilerOutputLevel = COMPILER_OUTPUT_LEVEL_ERROR
        )
    }

    @Test
    fun dumpsIrInAllOutputModes() {
        val sourceText = """
            // SOURCE
            // FILE: Sample.kt
            package demo
            fun add(a: Int, b: Int): Int = a + b
        """.trimIndent()

        // 1. Jetpack Compose style with custom 2-space indent
        val jcModule = KotlinModule(
            TextBasedModuleInfoLoader(sourceText).loadSourceModuleInfos().single(),
            compilerPluginRegistrars = listOf(NoOpPluginRegistrar())
        )
        jcModule.checkResult(
            TextBasedModuleInfoLoader(
                """
                // SOURCE
                // EXPECT
                // FILE: Sample.kt.ir
                package demo
                fun add(a: Int, b: Int): Int {
                  return a + b
                }
                """.trimIndent()
            ).loadExpectModuleInfos().single(),
            checkGeneratedIr = true,
            irOutputType = IR_OUTPUT_TYPE_KOTLIN_LIKE_JC,
            irSourceIndent = "  "
        )

        // 2. Builtin Kotlin-like IR dump
        val builtinModule = KotlinModule(
            TextBasedModuleInfoLoader(sourceText).loadSourceModuleInfos().single(),
            compilerPluginRegistrars = listOf(NoOpPluginRegistrar())
        )
        builtinModule.checkResult(
            TextBasedModuleInfoLoader(
                """
                // SOURCE
                // EXPECT
                // FILE: Sample.kt.ir
                package demo

                fun add(a: Int, b: Int): Int {
                  return a.plus(other = b)
                }
                """.trimIndent()
            ).loadExpectModuleInfos().single(),
            checkGeneratedIr = true,
            irOutputType = IR_OUTPUT_TYPE_KOTLIN_LIKE,
            irSourceIndent = "  "
        )

        // 3. Raw IR dump
        val rawModule = KotlinModule(
            TextBasedModuleInfoLoader(sourceText).loadSourceModuleInfos().single(),
            compilerPluginRegistrars = listOf(NoOpPluginRegistrar())
        )
        rawModule.sourcePrinter.isEnabled = true
        rawModule.sourcePrinter.options.type = IR_OUTPUT_TYPE_RAW
        rawModule.compile()
        assertEquals(KotlinCompilation.ExitCode.OK, rawModule.compileResult?.exitCode)
        val rawIrFile = rawModule.irTransformedSourceDir.resolve("demo/Sample.kt.ir")
        assertTrue(rawIrFile.exists(), "Raw IR file should be generated")
        val rawContent = rawIrFile.readText()
        assertTrue(rawContent.contains("FILE fqName:demo fileName:Sample.kt"))
        assertTrue(rawContent.contains("FUN name:add"))
    }

    @Test
    fun checkGeneratedIrRejectsAlreadyCompiledModule() {
        val loader = TextBasedModuleInfoLoader(
            """
            // SOURCE
            // FILE: A.kt
            fun a() = 1
            // EXPECT
            // FILE: A.kt.ir
            """.trimIndent()
        )
        val module = KotlinModule(
            loader.loadSourceModuleInfos().single(),
            compilerPluginRegistrars = listOf(NoOpPluginRegistrar())
        )
        module.compile()

        assertFailsWith<IllegalStateException> {
            module.checkResult(
                loader.loadExpectModuleInfos().single(),
                checkGeneratedIr = true
            )
        }
    }

    @Test
    fun runsKspProcessorWithArgsAndChecksGeneratedFiles() {
        val loader = TextBasedModuleInfoLoader(
            """
            // SOURCE
            // KSP_ARGS: tag=v250
            // FILE: UseGenerated.kt [UseGeneratedKt#main]
            import generated.generatedTag
            fun main() {
                println(generatedTag())
            }
            // EXPECT
            // FILE: UseGeneratedKt.main.stdout
            v250
            // FILE: GeneratedInfo.kt
            package generated

            fun generatedTag(): String = "v250"
            """.trimIndent()
        )

        val module = KotlinModule(
            loader.loadSourceModuleInfos().single(),
            symbolProcessorProviders = listOf(EchoKspProvider())
        )
        module.checkResult(
            loader.loadExpectModuleInfos().single(),
            checkExitCode = true,
            executeEntries = true,
            checkGeneratedFiles = true
        )
    }

    @Test
    fun rejectsNonVoidOrMissingEntryFunctions() {
        val nonVoidLoader = TextBasedModuleInfoLoader(
            """
            // SOURCE
            // FILE: BadEntry.kt [BadEntryKt#returnsInt]
            fun returnsInt(): Int = 1
            """.trimIndent()
        )
        val nonVoidModule = KotlinModule(nonVoidLoader.loadSourceModuleInfos().single())
        assertFailsWith<IllegalStateException> {
            nonVoidModule.runJvm()
        }

        val missingLoader = TextBasedModuleInfoLoader(
            """
            // SOURCE
            // FILE: MissingEntry.kt [MissingEntryKt#doesNotExist]
            fun other() {}
            """.trimIndent()
        )
        val missingModule = KotlinModule(missingLoader.loadSourceModuleInfos().single())
        assertFailsWith<IllegalStateException> {
            missingModule.runJvm()
        }
    }
}
