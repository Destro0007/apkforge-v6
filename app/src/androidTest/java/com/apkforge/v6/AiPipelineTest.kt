package com.apkforge.v6

import androidx.test.platform.app.InstrumentationRegistry
import com.apkforge.v6.data.model.Project
import com.apkforge.v6.domain.ai.*
import com.apkforge.v6.domain.build.ProjectAssembler
import com.apkforge.v6.domain.template.OfflineTemplateGallery
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeNoException
import org.junit.Test
import java.io.File

/** Fake model that answers in the exact format the app asks the AI for. */
private class FakeProvider(private val files: String) : AiProvider {
    override val name = "fake"
    override fun listModels() = listOf(AiModel("fake/free", "Fake", 0, true))
    override fun chat(model: String, systemPrompt: String, messages: List<ChatMessage>): String =
        "APP_NAME: Ai Hello\nPACKAGE: com.apkforge.user.aihello\nDESCRIPTION: test app\n\n" +
        "PLAN_START\nSCREENS: Main\nDATA: none\nDEPS: \nARCH: simple\nFEATURES: greeting\nPLAN_END\n\n" + files
    override fun test(model: String): String? = null
}

class AiPipelineTest {
    @Test
    fun aiGeneratedAppAssemblesAndExports() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val files = OfflineTemplateGallery.all.first { it.id == "hello_world" }.files
        val res = runBlocking { AppGeneratorAgent(FakeProvider(files), "fake/free").generateApp("hello app", "Utility", 1L) }
        assertNull("generation error: ${res.error}", res.error)
        assertTrue("no files generated", res.files.isNotEmpty())
        assertEquals("Ai Hello", res.projectName)
        val pkg = Regex("""(?m)^\s*package\s+([\w.]+)""").find(res.files.first { it.path.endsWith(".kt") }.content)!!.groupValues[1]
        val out = ProjectAssembler.assemble(ctx, Project(id = 1L, name = "ai-generated", applicationId = pkg), res.files, "debug")
        assertTrue(out.keys.any { it.endsWith("build.gradle.kts") })
        val dir = File(ctx.filesDir, "export/ai_generated")
        for ((p, c) in out) File(dir, p).apply { parentFile?.mkdirs(); writeText(c) }
    }

    @Test
    fun openRouterFreeModelListLoads() {
        val models = try { OpenRouterProvider("").listModels() } catch (e: Exception) { assumeNoException("no network", e); return }
        assertTrue("no models returned", models.isNotEmpty())
        assertTrue("no free models found", models.any { it.isFree })
    }

    @Test
    fun pastedCodeBecomesBuildableProject() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val pkg = com.apkforge.v6.ui.simple.simplePackage("Paste Test")
        val prompt = com.apkforge.v6.ui.simple.simplePrompt("Paste Test", "shows a counter")
        assertTrue(prompt.contains("package $pkg"))
        val code = "```kotlin\npackage $pkg\n\nimport android.os.Bundle\nimport androidx.activity.ComponentActivity\nimport androidx.activity.compose.setContent\nimport androidx.compose.material3.*\nimport androidx.compose.runtime.*\n\nclass MainActivity : ComponentActivity() {\n    override fun onCreate(savedInstanceState: Bundle?) {\n        super.onCreate(savedInstanceState)\n        setContent { MaterialTheme { var n by remember { mutableStateOf(0) }; Button(onClick = { n++ }) { Text(\"Count \$n\") } } }\n    }\n}\n```"
        val files = com.apkforge.v6.ui.simple.simpleFiles(1L, pkg, code, "")
        assertEquals(1, files.size)
        assertTrue(files[0].path.endsWith("MainActivity.kt"))
        assertFalse(files[0].content.contains("```"))
        val out = ProjectAssembler.assemble(ctx, Project(id = 1L, name = "Paste Test", applicationId = pkg), files, "debug")
        val dir = File(ctx.filesDir, "export/simple_paste")
        for ((p, c) in out) File(dir, p).apply { parentFile?.mkdirs(); writeText(c) }
    }
}
