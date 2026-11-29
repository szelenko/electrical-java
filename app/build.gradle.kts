plugins {
    application
    alias(libs.plugins.javafx)
    alias(libs.plugins.jlink)
}

val javafxVersion = libs.versions.javafx.sdk.get()

javafx {
    version = javafxVersion
    modules = listOf("javafx.controls")
}

dependencies {
    implementation(project(":core"))
    implementation(libs.atlantafx.base)
    implementation(libs.ikonli.javafx)
    implementation(libs.ikonli.materialdesign2)
    implementation(libs.pdfbox)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testImplementation(libs.testfx.junit5)
    testImplementation(libs.monocle)
    // TestFX's query API mentions Hamcrest matchers; the tests compile against them
    testImplementation(libs.hamcrest)
    testRuntimeOnly(libs.junit.platform.launcher)
}

application {
    mainModule = "app.electrical.app"
    mainClass = "app.electrical.app.ElectricalApp"
}

// JavaFX loads native libraries; Java 25 warns unless native access is enabled for the module
val nativeAccess = "--enable-native-access=javafx.graphics"

// PDFBox 3 uses sun.misc.Unsafe to unmap its files: jdk.unsupported must be present (resolved in the image by the
// merged module below, added by hand when the application runs from Gradle)
val unsupportedModule = "jdk.unsupported"

tasks.named<JavaExec>("run") {
    jvmArgs(nativeAccess, "--add-modules=$unsupportedModule")
}

tasks.test {
    // tests run on the class path (unnamed module)
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    // Headless UI tests: Monocle software pipeline, no display needed.
    // Never touch the user's real panels from tests (the smoke test sets its own temp directory).
    systemProperty("electrical.data.dir", layout.buildDirectory.dir("test-data").get().asFile.absolutePath)
    systemProperty("testfx.headless", "true")
    systemProperty("glass.platform", "Monocle")
    systemProperty("monocle.platform", "Headless")
    systemProperty("prism.order", "sw")
    systemProperty("prism.text", "t2k")
}

// the third-party licences and notices ship inside the runtime image (and so in the jpackage output)
tasks.named("jlink") {
    doLast {
        copy {
            from(layout.projectDirectory.dir("src/packaging/legal"))
            into(jlink.imageDir.dir("legal"))
        }
    }
}

jlink {
    options = listOf("--strip-debug", "--no-header-files", "--no-man-pages", "--compress", "zip-6")
    mergedModule {
        additive = true
        requires(unsupportedModule)
    }
    launcher {
        name = "electrical"
        // the heap limit is half of the memory (the default is a quarter): the undo history of a big panel is large
        jvmArgs = listOf(nativeAccess, "-XX:MaxRAMPercentage=50")
    }
    jpackage {
        imageName = "Electrical"
        installerName = "Electrical"
        appVersion = project.version.toString()
        vendor = "Electrical"
        val icons = layout.projectDirectory.dir("src/packaging/icons")
        val operatingSystem = org.gradle.internal.os.OperatingSystem.current()
        when {
            // built and verified on Linux (needs dpkg-deb and fakeroot)
            operatingSystem.isLinux -> {
                installerType = "deb"
                imageOptions = listOf("--icon", icons.file("electrical-512.png").asFile.path)
                installerOptions = listOf("--linux-package-name", "electrical", "--linux-shortcut",
                        "--linux-menu-group", "Office", "--description", "Electrical panel builder (offline)")
            }
            // configured only: needs a Windows host with the WiX Toolset
            operatingSystem.isWindows -> {
                installerType = "msi"
                imageOptions = listOf("--icon", icons.file("electrical.ico").asFile.path)
                installerOptions = listOf("--win-menu", "--win-shortcut", "--win-dir-chooser", "--win-per-user-install")
            }
            // configured only: needs a macOS host; add --icon with an .icns made by iconutil from the PNGs there
            operatingSystem.isMacOsX -> {
                installerType = "dmg"
                installerOptions = listOf("--mac-package-name", "Electrical")
            }
        }
    }
}
