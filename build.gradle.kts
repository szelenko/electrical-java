plugins {
    jacoco
}

repositories {
    mavenCentral()
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

subprojects {
    group = "app.electrical"
    // jpackage on macOS rejects a 0.x major version
    version = "1.2.0"

    repositories {
        mavenCentral()
    }

    plugins.withType<JavaPlugin> {
        extensions.configure<JavaPluginExtension> {
            toolchain {
                languageVersion = JavaLanguageVersion.of(25)
            }
        }
        tasks.withType<Test>().configureEach {
            useJUnitPlatform()
        }

        // Coverage reporting only (no thresholds, not part of `check`): ./gradlew test jacocoTestReport
        apply(plugin = "jacoco")
        extensions.configure<JacocoPluginExtension> {
            toolVersion = libs.versions.jacoco.get()
        }
        tasks.withType<Test>().configureEach {
            // instrument project classes only (not JavaFX, Jackson, JDK, ...)
            extensions.configure<JacocoTaskExtension> { includes = listOf("app.electrical.*") }
        }
        tasks.withType<JacocoReport>().configureEach {
            // the report reads the `test` task's data only; it never triggers the tests itself
            executionData.setFrom(layout.buildDirectory.file("jacoco/test.exec"))
            reports {
                html.required = true
                xml.required = true
            }
        }
    }
}

// Both modules in one report: ./gradlew test jacocoAggregateReport -> build/reports/jacoco/jacocoAggregateReport
tasks.register<JacocoReport>("jacocoAggregateReport") {
    group = "verification"
    description = "Merged coverage report of core and app (run after `test`)"
    val modules = subprojects.map { it.the<SourceSetContainer>()["main"] }
    classDirectories.setFrom(modules.map { it.output.classesDirs })
    sourceDirectories.setFrom(modules.map { it.allJava.srcDirs })
    executionData.setFrom(subprojects.map { it.layout.buildDirectory.file("jacoco/test.exec") })
    mustRunAfter(subprojects.map { "${it.path}:test" })
    reports {
        html.required = true
        xml.required = true
    }
}
