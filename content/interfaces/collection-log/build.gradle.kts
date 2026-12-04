plugins {
    id("base-conventions")
    id("integration-test-suite")
}

dependencies {
    implementation(libs.fastutil)
    implementation(projects.api.drops)
    implementation(projects.api.pluginCommons)
    implementation(projects.content.interfaces.notificationDisplay)
    integrationImplementation(projects.api.player)
    integrationImplementation(projects.content.interfaces.notificationDisplay)
}
