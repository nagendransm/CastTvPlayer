package com.personal.casttvplayer.upnp

import com.personal.casttvplayer.model.SubtitleResource
import com.personal.casttvplayer.model.UpnpItem
import com.personal.casttvplayer.player.SubtitleUtils
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

object DidlLiteParser {

    private data class RawRes(
        val url: String,
        val protocolInfo: String,
        val duration: String,
        val resolution: String,
        val size: Long
    )

    fun parse(didlXml: String): List<UpnpItem> {
        if (didlXml.isBlank()) return emptyList()

        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(InputSource(StringReader(didlXml)))

        val items = mutableListOf<UpnpItem>()
        val standaloneSubtitles = mutableListOf<SubtitleResource>()

        val root = doc.documentElement
        val children = root.childNodes
        for (i in 0 until children.length) {
            val el = children.item(i) as? Element ?: continue
            when (el.localName ?: el.tagName) {
                "container" -> {
                    val id = el.getAttribute("id")
                    if (id.isNotBlank()) {
                        items.add(
                            UpnpItem.Container(
                                id = id,
                                parentId = el.getAttribute("parentID"),
                                title = firstTextByLocalName(el, "title").ifBlank { "Folder" },
                                childCount = el.getAttribute("childCount").toIntOrNull() ?: 0
                            )
                        )
                    }
                }

                "item" -> {
                    val id = el.getAttribute("id")
                    if (id.isBlank()) continue
                    val parentId = el.getAttribute("parentID")
                    val title = firstTextByLocalName(el, "title").ifBlank { "Video" }
                    val upnpClass = firstTextByLocalName(el, "class")

                    val rawResources = mutableListOf<RawRes>()
                    val subtitles = mutableListOf<SubtitleResource>()

                    val resNodes = el.getElementsByTagNameNS("*", "res")
                    for (r in 0 until resNodes.length) {
                        val resEl = resNodes.item(r) as? Element ?: continue
                        val url = resEl.textContent?.trim().orEmpty()
                        if (url.isEmpty()) continue
                        val protocolInfo = resEl.getAttribute("protocolInfo")
                        if (isSubtitleResource(protocolInfo, url)) {
                            subtitles.add(
                                SubtitleResource(
                                    url = url,
                                    mimeType = extractMimeFromProtocolInfo(protocolInfo),
                                    label = title
                                )
                            )
                        } else {
                            rawResources.add(
                                RawRes(
                                    url = url,
                                    protocolInfo = protocolInfo,
                                    duration = resEl.getAttribute("duration"),
                                    resolution = resEl.getAttribute("resolution"),
                                    size = resEl.getAttribute("size").toLongOrNull() ?: 0L
                                )
                            )
                        }
                    }

                    for (tag in listOf("CaptionInfoEx", "CaptionInfo", "subtitlefile")) {
                        val capNodes = el.getElementsByTagNameNS("*", tag)
                        for (c in 0 until capNodes.length) {
                            val capEl = capNodes.item(c) as? Element ?: continue
                            val url = capEl.textContent?.trim().orEmpty()
                            if (url.isNotEmpty()) {
                                val type = capEl.getAttributeNS("*", "type").ifBlank { capEl.getAttribute("type") }
                                val lang = capEl.getAttributeNS("*", "lang").ifBlank { capEl.getAttribute("lang") }
                                subtitles.add(
                                    SubtitleResource(
                                        url = url,
                                        mimeType = type,
                                        language = lang,
                                        label = lang.ifBlank { "DLNA Subtitle" }
                                    )
                                )
                            }
                        }
                    }

                    val videoRes = rawResources.firstOrNull {
                        isVideoResource(upnpClass, it.protocolInfo, it.url)
                    }
                    if (videoRes != null) {
                        items.add(
                            UpnpItem.VideoItem(
                                id = id,
                                parentId = parentId,
                                title = title,
                                streamUrl = videoRes.url,
                                mimeType = extractMimeFromProtocolInfo(videoRes.protocolInfo),
                                durationMs = parseDurationMs(videoRes.duration),
                                resolution = videoRes.resolution,
                                sizeBytes = videoRes.size,
                                subtitleUrls = subtitles
                            )
                        )
                    } else if (subtitles.isNotEmpty()) {
                        standaloneSubtitles.addAll(subtitles)
                    }
                }
            }
        }

        if (standaloneSubtitles.isEmpty()) return items

        return items.map { item ->
            if (item is UpnpItem.VideoItem) {
                val baseVideoName = item.title.substringBeforeLast('.').lowercase()
                val matched = standaloneSubtitles.filter { sub ->
                    val subBase = sub.label.substringBeforeLast('.').lowercase()
                    subBase == baseVideoName || subBase.startsWith("$baseVideoName.")
                }
                if (matched.isNotEmpty()) {
                    item.copy(subtitleUrls = (item.subtitleUrls + matched).distinctBy { it.url })
                } else {
                    item
                }
            } else {
                item
            }
        }
    }

    private fun firstTextByLocalName(root: Element, localName: String): String {
        val nodes = root.getElementsByTagNameNS("*", localName)
        if (nodes.length == 0) return ""
        return nodes.item(0)?.textContent?.trim().orEmpty()
    }

    internal fun isSubtitleResource(protocolInfo: String, url: String): Boolean {
        val lowerProto = protocolInfo.lowercase()
        if (lowerProto.contains("smi") ||
            lowerProto.contains("srt") ||
            lowerProto.contains("subrip") ||
            lowerProto.contains("ssa") ||
            lowerProto.contains("ass") ||
            lowerProto.contains("vtt") ||
            lowerProto.contains("text/")
        ) {
            return true
        }
        return SubtitleUtils.isSupportedSubtitlePath(url)
    }

    internal fun isVideoResource(upnpClass: String, protocolInfo: String, url: String): Boolean {
        if (upnpClass.startsWith("object.item.videoItem", ignoreCase = true)) return true
        val lowerProto = protocolInfo.lowercase()
        if (lowerProto.contains("video/")) return true
        val cleanUrl = url.substringBefore('?').lowercase()
        return cleanUrl.endsWith(".mkv") ||
            cleanUrl.endsWith(".mp4") ||
            cleanUrl.endsWith(".avi") ||
            cleanUrl.endsWith(".mov") ||
            cleanUrl.endsWith(".ts") ||
            cleanUrl.endsWith(".m2ts") ||
            cleanUrl.endsWith(".webm")
    }

    internal fun extractMimeFromProtocolInfo(protocolInfo: String): String {
        val parts = protocolInfo.split(':')
        return if (parts.size >= 3) parts[2] else ""
    }

    internal fun parseDurationMs(duration: String): Long {
        if (duration.isBlank()) return 0L
        val parts = duration.trim().split(':')
        if (parts.size != 3) return 0L
        return try {
            val hours = parts[0].toLong()
            val minutes = parts[1].toLong()
            val secondsDouble = parts[2].toDouble()
            ((hours * 3600L + minutes * 60L) * 1000L) + (secondsDouble * 1000.0).toLong()
        } catch (_: NumberFormatException) {
            0L
        }
    }
}
