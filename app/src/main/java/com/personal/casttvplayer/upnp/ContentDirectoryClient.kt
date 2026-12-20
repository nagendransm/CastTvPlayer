package com.personal.casttvplayer.upnp

import com.personal.casttvplayer.model.UpnpItem
import com.personal.casttvplayer.model.UpnpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

class ContentDirectoryClient(
    private val httpClient: OkHttpClient
) {
    companion object {
        private val XML_MEDIA_TYPE = "text/xml; charset=\"utf-8\"".toMediaType()
        private const val SOAP_ACTION =
            "\"urn:schemas-upnp-org:service:ContentDirectory:1#Browse\""
    }

    suspend fun browseChildren(
        server: UpnpServer,
        objectId: String = "0",
        startingIndex: Int = 0,
        requestedCount: Int = 500
    ): Result<List<UpnpItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val soapBody = buildBrowseEnvelope(
                objectId = objectId,
                startingIndex = startingIndex,
                requestedCount = requestedCount
            )
            val request = Request.Builder()
                .url(server.controlUrl)
                .header("SOAPACTION", SOAP_ACTION)
                .post(soapBody.toRequestBody(XML_MEDIA_TYPE))
                .build()

            val responseXml = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("UPnP Browse failed with HTTP ${response.code}")
                }
                response.body?.string().orEmpty()
            }

            val didlXml = extractResultTag(responseXml)
            DidlLiteParser.parse(didlXml)
        }
    }

    internal fun buildBrowseEnvelope(
        objectId: String,
        startingIndex: Int,
        requestedCount: Int
    ): String {
        val escapedId = objectId
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        return """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                <u:Browse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1">
                  <ObjectID>$escapedId</ObjectID>
                  <BrowseFlag>BrowseDirectChildren</BrowseFlag>
                  <Filter>*</Filter>
                  <StartingIndex>$startingIndex</StartingIndex>
                  <RequestedCount>$requestedCount</RequestedCount>
                  <SortCriteria></SortCriteria>
                </u:Browse>
              </s:Body>
            </s:Envelope>
        """.trimIndent()
    }

    internal fun extractResultTag(soapResponseXml: String): String {
        if (soapResponseXml.isBlank()) return ""
        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(InputSource(StringReader(soapResponseXml)))

        val nodes = doc.getElementsByTagNameNS("*", "Result")
        if (nodes.length == 0) return ""
        return nodes.item(0)?.textContent.orEmpty()
    }
}
