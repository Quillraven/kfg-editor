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
    inputs.files(fileTree("assets"))
}
