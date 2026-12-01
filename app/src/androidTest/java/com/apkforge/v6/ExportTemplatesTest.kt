package com.apkforge.v6

import androidx.test.platform.app.InstrumentationRegistry
import com.apkforge.v6.data.model.Project
import com.apkforge.v6.domain.build.ProjectAssembler
import com.apkforge.v6.domain.template.OfflineTemplateGallery
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Runs the app's real generate pipeline (template -> parse -> ProjectAssembler.assemble)
 * for every built-in template and writes each project to disk so CI can compile it.
 */
class ExportTemplatesTest {
    @Test
    fun exportAllTemplates() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val root = File(ctx.getExternalFilesDir(null), "export").apply { deleteRecursively(); mkdirs() }
        val templates = OfflineTemplateGallery.all
        assertTrue("no templates", templates.isNotEmpty())
        for (t in templates) {
            val parsed = ProjectAssembler.parseAiResponse(1L, t.files)
            assertTrue("template ${t.id} produced no files", parsed.isNotEmpty())
            val pkg = parsed.firstNotNullOfOrNull {
                Regex("""(?m)^\s*package\s+([\w.]+)""").find(it.content)?.groupValues?.get(1)
            } ?: "com.example.${t.id.replace(Regex("[^a-z0-9]"), "")}"
            val project = Project(id = 1L, name = t.id.replace('_', '-'), applicationId = pkg)
            val out = ProjectAssembler.assemble(ctx, project, parsed, "debug")
            val dir = File(root, t.id)
            for ((path, content) in out) {
                File(dir, path).apply { parentFile?.mkdirs(); writeText(content) }
            }
        }
    }
}
