plugins {
    id("base-conventions")
    id("integration-test-suite")
}

dependencies {
    implementation(projects.api.pluginCommons)
    implementation(projects.api.spellsRunes)
    implementation(projects.content.interfaces.bank)
    integrationImplementation(libs.guice)
    integrationImplementation(projects.api.combat.combatCommons)
    integrationImplementation(projects.api.combat.combatWeapon)
    integrationImplementation(projects.api.config)
    integrationImplementation(projects.api.objPlugin)
    integrationImplementation(projects.api.player)
    integrationImplementation(projects.api.spells)
    integrationImplementation(projects.api.spellsRunes)
    integrationImplementation(projects.content.interfaces.bank)
    integrationImplementation(projects.content.skills.magic.utilitySpells)
    integrationImplementation(projects.content.skills.runecraft)
}
