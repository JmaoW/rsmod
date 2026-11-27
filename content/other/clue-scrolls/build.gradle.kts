plugins {
    id("base-conventions")
    id("integration-test-suite")
}

dependencies {
    implementation(projects.api.drops)
    implementation(projects.api.pluginCommons)
    implementation(projects.content.interfaces.collectionLog)
    testImplementation(projects.api.testing.testFactory)
    integrationImplementation(libs.guice)
    integrationImplementation(projects.api.drops)
    integrationImplementation(projects.api.invPlugin)
    integrationImplementation(projects.api.player)
    integrationImplementation(projects.api.pluginCommons)
    integrationImplementation(projects.content.interfaces.collectionLog)
}
