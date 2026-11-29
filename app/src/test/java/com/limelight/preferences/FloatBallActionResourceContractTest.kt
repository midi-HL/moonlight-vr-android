package com.limelight.preferences

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class FloatBallActionResourceContractTest {
    private val resourceDir = listOf(File("src/main/res"), File("app/src/main/res"))
        .first(File::isDirectory)
    private val actionValues = listOf(
        "none", "open_menu", "toggle_visibility", "show_perf_overlay", "unlock_host",
    )

    @Test
    fun everyConfigurationKeepsLabelsAlignedWithSupportedActions() {
        val defaults = arrays(File(resourceDir, "values"))
        val configurations = resourceDir.listFiles().orEmpty()
            .filter { it.isDirectory && (it.name == "values" || it.name.startsWith("values-")) }
        assertTrue("Resource configurations must be discovered", configurations.isNotEmpty())
        configurations.forEach { directory ->
            val resolved = defaults + arrays(directory)
            val values = resolved.getValue("float_ball_action_values")
            assertEquals("${directory.name}: action order or unsupported action", actionValues, values)
            assertEquals("${directory.name}: label count must match action values",
                values.size, resolved.getValue("float_ball_action_names").size)
            assertFalse("${directory.name}: removed keyboard action must stay unavailable",
                "open_keyboard" in values)
        }
    }

    @Test
    fun existingLocalizedLabelsDescribeTheActionAtTheSameIndex() {
        // Compare ID/label pairs so equal-length translations with shifted labels also fail.
        val expected = mapOf(
            "values" to listOf(
                "@string/float_ball_action_none", "@string/float_ball_action_open_menu",
                "@string/float_ball_action_toggle_visibility", "@string/float_ball_action_show_perf_overlay",
                "@string/quick_btn_unlock_host",
            ),
            "values-zh-rCN" to listOf(
                "无动作", "打开菜单", "切换悬浮球显隐", "显示性能监控图层", "指纹解锁主机",
            ),
            "values-zh-rTW" to listOf(
                "無動作", "打開選單", "切換懸浮球顯示或隱藏", "顯示效能監控圖層", "指紋解鎖主機",
            ),
        )
        val defaults = arrays(File(resourceDir, "values"))
        expected.forEach { (configuration, labels) ->
            val resolved = defaults + arrays(File(resourceDir, configuration))
            assertEquals("$configuration: ID/label mapping", actionValues.zip(labels),
                resolved.getValue("float_ball_action_values")
                    .zip(resolved.getValue("float_ball_action_names")))
        }
    }

    private fun arrays(directory: File): Map<String, List<String>> =
        directory.listFiles().orEmpty().asSequence()
            .filter { it.isFile && it.extension == "xml" }
            .flatMap { file ->
                val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(file).getElementsByTagName("string-array")
                (0 until nodes.length).asSequence().map { nodes.item(it) as Element }
            }
            .filter { it.getAttribute("name") in setOf("float_ball_action_names", "float_ball_action_values") }
            .associate { array ->
                val items = array.getElementsByTagName("item")
                array.getAttribute("name") to (0 until items.length)
                    .map { items.item(it).textContent.trim() }
            }
}
