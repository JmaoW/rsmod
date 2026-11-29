package org.rsmod.server.admin

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import java.nio.file.Files
import org.rsmod.content.areas.misc.isleofsouls.dungeons.GodWarsSettings
import org.rsmod.content.areas.misc.isleofsouls.event.AnnouncementConfig
import org.rsmod.content.areas.misc.isleofsouls.event.EventSettings
import org.rsmod.content.areas.misc.isleofsouls.event.EventSettingsKeys
import org.rsmod.content.areas.misc.isleofsouls.event.RespawnSettings
import org.rsmod.content.areas.misc.isleofsouls.event.SettingChange
import org.rsmod.content.areas.misc.isleofsouls.fightcaves.FightCaveSettings
import org.rsmod.content.areas.misc.isleofsouls.inferno.InfernoSettings

/** What a check of a settings file found. */
data class SettingsCheck(
    val error: String?,
    val changes: List<SettingChange> = emptyList(),
    val unknownKeys: List<String> = emptyList(),
)

/** `server.toml`'s settings. Both need a restart. */
data class ServerToml(val realm: String, val world: Int)

/**
 * Reads, checks and writes the settings files. Checks use the exact parsers the server uses, so a
 * file the panel accepts is one the server accepts.
 */
class PanelSettings(private val paths: PanelPaths) {
    fun eventText(): String =
        if (Files.exists(paths.eventSettings)) Files.readString(paths.eventSettings) else "{}\n"

    /**
     * Parses [text] with every parser that reads `event-settings.json` and diffs it against the
     * file.
     */
    fun checkEvent(text: String): SettingsCheck {
        val tree =
            try {
                EventSettingsKeys.parseTree(text)
            } catch (e: Exception) {
                return SettingsCheck(error = "not valid JSON: ${firstLine(e)}")
            }
        if (tree == null || !tree.isObject) {
            return SettingsCheck(error = "the file must hold a JSON object")
        }
        val settings =
            try {
                FightCaveSettings.parse(text)
                InfernoSettings.parse(text)
                RespawnSettings.parse(text)
                GodWarsSettings.parse(text)
                EventSettings.parse(text)
            } catch (e: Exception) {
                return SettingsCheck(error = firstLine(e))
            }
        val current =
            try {
                EventSettingsKeys.parseTree(eventText())
            } catch (_: Exception) {
                null
            }
        return SettingsCheck(
            error = null,
            changes = EventSettingsKeys.diff(current, tree),
            unknownKeys = settings.unknownKeys,
        )
    }

    fun writeEvent(text: String) {
        PanelFiles.writeAtomically(paths.eventSettings, pretty(text))
    }

    fun announcementsText(): String =
        if (Files.exists(paths.announcements)) Files.readString(paths.announcements) else "{}\n"

    fun checkAnnouncements(text: String): SettingsCheck =
        try {
            AnnouncementConfig.parse(text)
            SettingsCheck(error = null)
        } catch (e: Exception) {
            SettingsCheck(error = firstLine(e))
        }

    fun writeAnnouncements(text: String) {
        PanelFiles.writeAtomically(paths.announcements, pretty(text))
    }

    fun serverToml(): ServerToml {
        if (!Files.exists(paths.serverToml)) {
            return ServerToml(realm = "dev", world = 1)
        }
        var realm = "dev"
        var world = 1
        for (line in Files.readAllLines(paths.serverToml)) {
            val (key, value) =
                line.split('=', limit = 2).map(String::trim).takeIf { it.size == 2 } ?: continue
            when (key) {
                "realm" -> realm = value.trim('\'', '"')
                "world" -> world = value.toIntOrNull() ?: world
            }
        }
        return ServerToml(realm, world)
    }

    fun writeServerToml(toml: ServerToml, knownRealms: List<String>?) {
        validateServerToml(toml, knownRealms)
        val text = "realm = '${toml.realm}'\nworld = ${toml.world}\nfirst_launch = false\n"
        PanelFiles.writeAtomically(paths.serverToml, text)
    }

    /** Throws a [PanelException] saying what is wrong with [toml], if anything. */
    fun validateServerToml(toml: ServerToml, knownRealms: List<String>?) {
        if (!Regex("[a-z0-9_-]{1,32}").matches(toml.realm)) {
            throw PanelException("a realm name is lowercase letters, numbers, - and _")
        }
        if (knownRealms != null && toml.realm !in knownRealms) {
            throw PanelException(
                "there is no realm \"${toml.realm}\" in the database (known: ${knownRealms.joinToString()})"
            )
        }
        if (toml.world !in 1..2047) {
            throw PanelException("the world must be 1 to 2047")
        }
    }

    private fun pretty(text: String): String {
        val tree: JsonNode = mapper.readTree(text)
        return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(tree as ObjectNode) + "\n"
    }

    private fun firstLine(e: Exception): String =
        e.message?.lineSequence()?.first()?.trim()?.ifEmpty { null } ?: e.toString()

    private companion object {
        val mapper = ObjectMapper()
    }
}
