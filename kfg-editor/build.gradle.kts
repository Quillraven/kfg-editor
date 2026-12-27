plugins {
    id("kotlin-jvm")
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.kotlinCompose)
    alias(libs.plugins.mavenPublish)
}

group = "io.github.quillraven"
version = "0.3.0"

kotlin {
    explicitApi()
}

tasks.jar {
    // shown in the "About" dialog
    manifest { attributes("Implementation-Version" to project.version) }
}

mavenPublishing {
    publishToMavenCentral()
    // only the publish workflow has the key, publishing locally needs no signature
    if (providers.gradleProperty("signingInMemoryKey").isPresent) signAllPublications()

    pom {
        name = "kfg-editor"
        description = "A type-safe configuration editor for 2D pixel-art games, set up with a few lines of Kotlin."
        url = "https://github.com/Quillraven/kfg-editor"
        inceptionYear = "2026"

        licenses {
            license {
                name = "MIT License"
                url = "https://opensource.org/licenses/MIT"
            }
        }
        developers {
            developer {
                id = "Quillraven"
                name = "Quillraven"
                url = "https://github.com/Quillraven"
            }
        }
        scm {
            url = "https://github.com/Quillraven/kfg-editor"
            connection = "scm:git:https://github.com/Quillraven/kfg-editor.git"
            developerConnection = "scm:git:ssh://git@github.com/Quillraven/kfg-editor.git"
        }
    }
}

dependencies {
    api(libs.bundles.composeBundle)
    api(libs.kotlinxSerializationJson)

    testImplementation(kotlin("test"))
    testImplementation(libs.composeUiTest)
}
