import org.gradle.api.tasks.testing.logging.TestLogEvent

plugins {
    kotlin("jvm")
}

val versionCatalog = extensions.getByType<VersionCatalogsExtension>().named("libs")
val jvmVersion = versionCatalog.findVersion("jvmToolchainVersion").get().toString()

kotlin {
    jvmToolchain {
        languageVersion = JavaLanguageVersion.of(jvmVersion.toInt())
        vendor = JvmVendorSpec.AZUL
    }
    compilerOptions {
        freeCompilerArgs.addAll("-Xname-based-destructuring=complete", "-Wextra")
        allWarningsAsErrors = true
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()

    testLogging {
        events(
            TestLogEvent.FAILED,
            TestLogEvent.PASSED,
            TestLogEvent.SKIPPED
        )
    }
}
