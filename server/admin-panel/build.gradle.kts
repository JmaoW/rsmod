plugins {
    id("base-conventions")
    application
}

application {
    mainClass.set("org.rsmod.server.admin.AdminPanelKt")
    applicationName = "admin-panel"
}

dependencies {
    implementation(libs.bundles.logging)
    implementation(libs.jackson.databind)
    implementation(libs.jackson.dataformat.toml)
    implementation(libs.sqlite.jdbc)
    implementation(projects.api.pwHash)
    implementation(projects.api.realm)
    implementation(projects.engine.game)
    // The panel checks settings and edits the roster with the same code the server runs.
    implementation(projects.content.areas.misc.isleOfSouls)
}

// Gradle's Windows start script lists every jar on one `set CLASSPATH=` line, which is longer than
// cmd.exe accepts for this many jars ("The input line is too long"). The panel needs no jar order.
tasks.named<CreateStartScripts>("startScripts") {
    doLast {
        val script = windowsScript
        script.writeText(
            script.readText().replace(Regex("(?m)^set CLASSPATH=.*$")) { "set CLASSPATH=%APP_HOME%\\lib\\*" }
        )
    }
}

tasks.named<JavaExec>("run") {
    description = "Runs the Isle of Souls admin panel"
    workingDir = rootProject.projectDir
}
