plugins {
    id("kotlin-jvm")
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.kotlinCompose)
    `maven-publish`
}

group = "io.github.quillraven"
version = "0.1.0"

kotlin {
    explicitApi()
}

java {
    withSourcesJar()
}

tasks.jar {
    // shown in the "About" dialog
    manifest { attributes("Implementation-Version" to project.version) }
}

publishing {
    publications {
        create<MavenPublication>("library") { from(components["java"]) }
    }
}

dependencies {
    api(libs.bundles.composeBundle)
    api(libs.kotlinxSerializationJson)

    testImplementation(kotlin("test"))
    testImplementation(libs.composeUiTest)
}
