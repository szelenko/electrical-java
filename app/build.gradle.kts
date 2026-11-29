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

tasks.named<JavaExec>("run") {
    jvmArgs(nativeAccess)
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

jlink {
    options = listOf("--strip-debug", "--no-header-files", "--no-man-pages", "--compress", "zip-6")
    launcher {
        name = "electrical"
        jvmArgs = listOf(nativeAccess)
    }
    jpackage {
        imageName = "Electrical"
        installerName = "Electrical"
        appVersion = project.version.toString()
    }
}
