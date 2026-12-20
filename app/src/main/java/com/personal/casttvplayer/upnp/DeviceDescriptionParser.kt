package com.personal.casttvplayer.upnp

import com.personal.casttvplayer.model.UpnpServer
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

object DeviceDescriptionParser {

    fun parse(xml: String, locationUrl: String): UpnpServer? {
        if (xml.isBlank()) return null

        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(InputSource(StringReader(xml)))

        val urlBase = firstTextByLocalName(doc.documentElement, "URLBase")
        val friendlyName = firstTextByLocalName(doc.documentElement, "friendlyName")
        val udn = firstTextByLocalName(doc.documentElement, "UDN")
        val manufacturer = firstTextByLocalName(doc.documentElement, "manufacturer")

        var contentDirectoryControlUrl: String? = null
        val services = doc.getElementsByTagNameNS("*", "service")
        for (i in 0 until services.length) {
            val serviceEl = services.item(i) as? Element ?: continue
            val serviceType = firstTextByLocalName(serviceEl, "serviceType")
            val controlUrl = firstTextByLocalName(serviceEl, "controlURL")
            if (serviceType.contains("ContentDirectory", ignoreCase = true) && controlUrl.isNotBlank()) {
                contentDirectoryControlUrl = controlUrl
                break
            }
        }

        val rawControlUrl = contentDirectoryControlUrl ?: return null
        val resolvedControlUrl = resolveUrl(urlBase.ifBlank { locationUrl }, rawControlUrl)
            ?: return null

        return UpnpServer(
            udn = udn.ifBlank { locationUrl },
            friendlyName = friendlyName.ifBlank { locationUrl },
            locationUrl = locationUrl,
            controlUrl = resolvedControlUrl,
            manufacturer = manufacturer
        )
    }

    private fun firstTextByLocalName(root: Element, localName: String): String {
        val nodes = root.getElementsByTagNameNS("*", localName)
        if (nodes.length == 0) return ""
        return nodes.item(0)?.textContent?.trim().orEmpty()
    }

    internal fun resolveUrl(baseUrl: String, relativeOrAbsolute: String): String? {
        if (relativeOrAbsolute.startsWith("http://", ignoreCase = true) ||
            relativeOrAbsolute.startsWith("https://", ignoreCase = true)
        ) {
            return relativeOrAbsolute
        }
        val base = baseUrl.toHttpUrlOrNull() ?: return null
        return base.resolve(relativeOrAbsolute)?.toString()
    }
}
