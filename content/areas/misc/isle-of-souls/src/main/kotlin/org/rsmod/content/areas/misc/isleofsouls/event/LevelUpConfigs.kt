package org.rsmod.content.areas.misc.isleofsouls.event

import org.rsmod.api.config.refs.stats
import org.rsmod.api.type.refs.comp.ComponentReferences
import org.rsmod.api.type.refs.interf.InterfaceReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.varbit.VarBitReferences
import org.rsmod.game.type.comp.ComponentType
import org.rsmod.game.type.stat.StatType

typealias levelup_interfaces = LevelUpInterfaces

typealias levelup_components = LevelUpComponents

typealias levelup_spotanims = LevelUpSpotanims

typealias levelup_varbits = LevelUpVarBits

object LevelUpInterfaces : InterfaceReferences() {
    /** The chatbox pop-up: "Congratulations, you just advanced a ... level." */
    val display = find("levelup_display")
}

object LevelUpComponents : ComponentReferences() {
    val text1 = find("levelup_display:text1")
    val text2 = find("levelup_display:text2")
    val continue_button = find("levelup_display:continue")
    val combat = find("levelup_display:combat")

    /**
     * The skill pictures, each a hidden layer that the pop-up reveals for its skill. The interface
     * has no picture for Hunter, so a Hunter level-up shows the pop-up without one.
     */
    val attack = find("levelup_display:attack")
    val defence = find("levelup_display:defence")
    val strength = find("levelup_display:strength")
    val hitpoints = find("levelup_display:hitpoints")
    val ranged = find("levelup_display:ranging")
    val prayer = find("levelup_display:prayer")
    val magic = find("levelup_display:magic")
    val cooking = find("levelup_display:cooking")
    val woodcutting = find("levelup_display:woodcutting")
    val fletching = find("levelup_display:fletching")
    val fishing = find("levelup_display:fishing")
    val firemaking = find("levelup_display:firemaking")
    val crafting = find("levelup_display:crafting")
    val smithing = find("levelup_display:smithing")
    val mining = find("levelup_display:mining")
    val herblore = find("levelup_display:herblore")
    val agility = find("levelup_display:agility")
    val thieving = find("levelup_display:thieving")
    val slayer = find("levelup_display:slayer")
    val farming = find("levelup_display:farming")
    val runecrafting = find("levelup_display:runecrafting")
    val construction = find("levelup_display:construction")

    private val skills: Map<Int, ComponentType> by lazy {
        mapOf(
            stats.attack.id to attack,
            stats.defence.id to defence,
            stats.strength.id to strength,
            stats.hitpoints.id to hitpoints,
            stats.ranged.id to ranged,
            stats.prayer.id to prayer,
            stats.magic.id to magic,
            stats.cooking.id to cooking,
            stats.woodcutting.id to woodcutting,
            stats.fletching.id to fletching,
            stats.fishing.id to fishing,
            stats.firemaking.id to firemaking,
            stats.crafting.id to crafting,
            stats.smithing.id to smithing,
            stats.mining.id to mining,
            stats.herblore.id to herblore,
            stats.agility.id to agility,
            stats.thieving.id to thieving,
            stats.slayer.id to slayer,
            stats.farming.id to farming,
            stats.runecrafting.id to runecrafting,
            stats.construction.id to construction,
        )
    }

    fun skill(stat: StatType): ComponentType? = skills[stat.id]
}

object LevelUpSpotanims : SpotanimReferences() {
    val level_up = find("levelup_anim")
    val level_99 = find("levelup_99_anim")
}

object LevelUpVarBits : VarBitReferences() {
    /**
     * "Disable level-up interface" in the all-settings screen: 1 means no pop-up (the chat message,
     * graphic and sounds stay). The toggle sets it with a client-side `set_varbit`, so the server
     * only knows it through [LevelUpScripts].
     */
    val option_level_up_message = find("option_level_up_message")
}
