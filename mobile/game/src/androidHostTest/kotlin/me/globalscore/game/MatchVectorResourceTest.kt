package me.globalscore.game

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Density
import java.io.File
import java.lang.reflect.InvocationTargetException
import kotlin.test.*

class MatchVectorResourceTest {
    private val vectorFile: File get() = generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
        .flatMap { root -> listOf("src", "game/src", "mobile/game/src").map { File(root, "$it/commonMain/composeResources/drawable/huge_arrow_up_01.xml") }.asSequence() }
        .first { it.isFile }

    private fun parse(bytes: ByteArray): ImageVector {
        val element = Class.forName("org.jetbrains.compose.resources.ImageResources_jvmAndAndroidKt")
            .getMethod("toXmlElement", ByteArray::class.java).invoke(null, bytes)
        val elementType = Class.forName("org.jetbrains.compose.resources.vector.xmldom.Element")
        return Class.forName("org.jetbrains.compose.resources.vector.XmlVectorParserKt")
            .getMethod("toImageVector", elementType, Density::class.java)
            .invoke(null, element, Density(1f)) as ImageVector
    }

    @Test fun substitutionArrowLoadsWithTheSameComposeParserUsedOnAndroid() {
        val image = parse(vectorFile.readBytes())
        assertEquals(24f, image.viewportWidth)
        assertEquals(24f, image.viewportHeight)
        assertEquals(1, image.root.size)
    }

    @Test fun rankChartAnalysisLoadsWithTheComposeParser() {
        val image = parse(File(vectorFile.parentFile, "huge_chart_analysis.xml").readBytes())
        assertEquals(24f, image.viewportWidth)
        assertEquals(24f, image.viewportHeight)
        assertEquals(1, image.root.size)
    }

    @Test fun reproducesTheCrashFromAnAndroidColorReference() {
        val invalid = vectorFile.readText().replace("#00000000", "@android:color/transparent").toByteArray()
        val failure = assertFailsWith<InvocationTargetException> { parse(invalid) }
        assertIs<IllegalArgumentException>(failure.cause)
        assertTrue(failure.cause!!.message.orEmpty().contains("Invalid color value"))
    }
}
