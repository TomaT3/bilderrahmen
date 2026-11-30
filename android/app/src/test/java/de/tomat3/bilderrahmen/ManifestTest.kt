package de.tomat3.bilderrahmen

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

class ManifestTest {
    private val androidNs = "http://schemas.android.com/apk/res/android"

    private fun mainActivity(): Element {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val doc = factory.newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))
        val activities = doc.getElementsByTagName("activity")
        return (0 until activities.length).map { activities.item(it) as Element }
            .single { it.getAttributeNS(androidNs, "name") == ".MainActivity" }
    }

    /**
     * Direkt nach dem Booten hat die Mali-GPU des CF106F zu wenig Speicher; die Textur des Fotos scheitert dann mit
     * "GL error: Out of memory!" und der Rahmen bleibt schwarz, bis ein neues Bild kommt. Ohne Hardware-Beschleunigung
     * zeichnet Android das Standbild per Software und braucht keine GPU-Textur.
     */
    @Test fun mainActivityDrawsWithoutGpu() {
        assertEquals("false", mainActivity().getAttributeNS(androidNs, "hardwareAccelerated"))
    }
}
