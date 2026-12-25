plugins {
    id("kotlin-jvm")
    alias(libs.plugins.kotlinSerialization)
}

dependencies {
    implementation(project(":kfg-editor"))

    testImplementation(kotlin("test"))
}

listOf("Slime", "Fox").forEach { demo ->
    tasks.register<JavaExec>("run$demo") {
        group = "demo"
        description = "Opens the editor of the ${demo.lowercase()} demo"

        mainClass.set("io.github.quillraven.kfgeditor.demo.${demo.lowercase()}.${demo}EditorKt")
        classpath = sourceSets.main.get().runtimeClasspath
    }
}

tasks.test {
    // read by the tests but not part of the resources of this module
    inputs.files(fileTree("assets"))
}
