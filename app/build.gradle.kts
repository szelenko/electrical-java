import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.DigestInputStream
import java.security.MessageDigest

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
    // release JSON of the update check (already bundled through core)
    implementation(libs.jackson.databind)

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

// JVM options of every launcher: the jlink launcher script, the Windows shortcuts and the AppImage AppRun
// (the heap limit is half of the memory, the default is a quarter: the undo history of a big panel is large)
val jvmOptions = listOf(nativeAccess, "-XX:MaxRAMPercentage=50")
val jlinkOptions = listOf("--strip-debug", "--no-header-files", "--no-man-pages", "--compress", "zip-6")

// PDFBox 3 uses sun.misc.Unsafe to unmap its files: jdk.unsupported must be present (resolved in the image by the
// merged module below, added by hand when the application runs from Gradle)
val unsupportedModule = "jdk.unsupported"

// The update check is the only network code (java.net.http, HTTPS to GitHub; the EC algorithms live in java.base)
val httpModule = "java.net.http"

tasks.named<JavaExec>("run") {
    jvmArgs(nativeAccess, "--add-modules=$unsupportedModule")
}

// ---------------------------------------------------------------------------------------------------------------------
// Offline documentation: the MkDocs site built a second time for file:// (mkdocs-offline.yml, OFFLINE=true) in a Docker
// container (no network while it runs, the invoking user, the project read-only) from a small local image with the pinned
// requirements. It is shipped as `docs/` inside every runtime image (java.home/docs) and opened by the Help button.
// Not part of `check`; needs a running Docker daemon.
// ---------------------------------------------------------------------------------------------------------------------

val docsImage = libs.versions.docs.image.get()
val docsDockerfile = layout.projectDirectory.file("src/packaging/docs/Dockerfile")
// every transitive version of docs/requirements.txt (the GitHub Pages workflow installs requirements.txt itself)
val docsRequirements = layout.projectDirectory.file("src/packaging/docs/requirements.lock")
val docsShim = layout.projectDirectory.file("src/packaging/docs/overrides/assets/javascripts/iframe-worker-shim.js")
val docsShimSha256 = libs.versions.docs.iframe.shim.sha256.get()
val docsImageTag = provider {
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(docsDockerfile.asFile.readBytes())
    digest.update(docsRequirements.asFile.readBytes())
    digest.update(docsImage.toByteArray())
    "electrical-docs:" + digest.digest().joinToString("") { "%02x".format(it) }.take(12)
}
val offlineDocsDir = layout.buildDirectory.dir("offline-docs")

val docsDockerImage = tasks.register("docsDockerImage") {
    description = "Builds the local documentation image (pinned mkdocs requirements) unless its tag already exists"
    inputs.file(docsDockerfile)
    inputs.file(docsRequirements)
    inputs.property("base", docsImage)
    doLast {
        val tag = docsImageTag.get()
        val exists = ProcessBuilder("docker", "image", "inspect", tag).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor() == 0
        if (exists) return@doLast
        // the build context is src/packaging/docs (it holds requirements.lock; overrides/ is dockerignored)
        val build = ProcessBuilder("docker", "build", "--build-arg", "BASE=$docsImage", "-t", tag,
                "-f", docsDockerfile.asFile.path, docsRequirements.asFile.parent).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.INHERIT).start().waitFor()
        check(build == 0) { "docker build of $tag failed (is the Docker daemon running? sudo systemctl start docker)" }
    }
}

val offlineDocs = tasks.register<Exec>("offlineDocs") {
    group = "documentation"
    description = "Builds the offline copy of the documentation (MkDocs in Docker) -> build/offline-docs"
    dependsOn(docsDockerImage)
    inputs.dir(rootProject.layout.projectDirectory.dir("docs"))
    inputs.file(rootProject.layout.projectDirectory.file("mkdocs.yml"))
    inputs.file(rootProject.layout.projectDirectory.file("mkdocs-offline.yml"))
    inputs.dir(layout.projectDirectory.dir("src/packaging/docs/overrides"))
    inputs.file(docsDockerfile)
    inputs.property("docsImage", docsImage)
    outputs.dir(offlineDocsDir)
    inputs.file(docsRequirements)
    doFirst {
        val digest = MessageDigest.getInstance("SHA-256")
        val shimHash = sha256Hex(digest.also { it.update(docsShim.asFile.readBytes()) })
        if (shimHash != docsShimSha256) {
            throw GradleException("iframe-worker-shim.js has sha256 $shimHash but docs-iframe-shim-sha256 pins $docsShimSha256")
        }
        val out = offlineDocsDir.get().asFile
        delete(out)
        out.mkdirs()
        fun id(option: String) = providers.exec { commandLine("id", option) }.standardOutput.asText.get().trim()
        commandLine("docker", "run", "--rm", "--network", "none", "-u", "${id("-u")}:${id("-g")}", "-e", "HOME=/tmp",
                "-e", "OFFLINE=true", "-v", "${rootProject.projectDir.absolutePath}:/work:ro", "-v", "${out.absolutePath}:/out",
                "-w", "/work", docsImageTag.get(), "mkdocs", "build", "--strict", "-f", "mkdocs-offline.yml", "--site-dir", "/out")
    }
    doLast { verifyNoRemoteAssets(offlineDocsDir.get().asFile) }
}

/**
 * Copies the offline documentation into the runtime image [target] as `docs/` (java.home/docs at run time), without the
 * source maps and the lunr language packs (the search index is English only, the worker loads no pack for it).
 */
fun Project.copyOfflineDocs(target: Directory) {
    copy {
        from(offlineDocsDir) {
            exclude("**/*.map", "assets/javascripts/lunr/**")
        }
        into(target.dir("docs"))
    }
}

/** Fails when the built site loads anything from the network (scripts, styles, images, frames, CSS url/@import) or fetches repository facts. */
fun verifyNoRemoteAssets(site: File) {
    val loaded = Regex("""<(?:script|link|img|iframe|source|video|audio|embed)\b[^>]*\b(?:src|href|srcset)="(?:https?:)?//[^"]*"[^>]*>""")
    val cssRemote = Regex("""url\(\s*['"]?(?:https?:)?//|@import\s+['"(]?\s*(?:https?:)?//""")
    val problems = mutableListOf<String>()
    site.walkTopDown().filter { it.isFile }.forEach { file ->
        val relative = file.relativeTo(site).path
        when (file.extension) {
            "html" -> {
                val text = file.readText()
                loaded.findAll(text).filterNot { it.value.contains("rel=\"canonical\"") }
                        .forEach { problems += "$relative loads ${it.value.take(120)}" }
                if (text.contains("data-md-component=\"source\"")) problems += "$relative fetches repository facts (data-md-component=source)"
            }
            "css" -> if (cssRemote.containsMatchIn(file.readText())) problems += "$relative has a remote url()/@import"
        }
    }
    if (problems.isNotEmpty()) throw GradleException("The offline documentation is not offline:\n" + problems.take(10).joinToString("\n"))
}

tasks.named<JavaExec>("run") {
    // the documentation is not built by `run` (it needs Docker): the Help button uses it when :app:offlineDocs has run
    doFirst {
        val docs = offlineDocsDir.get().asFile
        if (docs.resolve("index.html").isFile) {
            systemProperty("electrical.docs.dir", docs.absolutePath)
        }
    }
}

/** The headless JavaFX test setup (Monocle software pipeline, no display) shared by `test` and `screenshots`. */
fun Test.headlessFx() {
    // tests run on the class path (unnamed module)
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    // Never touch the user's real panels from tests (the smoke test sets its own temp directory).
    systemProperty("electrical.data.dir", layout.buildDirectory.dir("test-data").get().asFile.absolutePath)
    systemProperty("testfx.headless", "true")
    systemProperty("glass.platform", "Monocle")
    systemProperty("monocle.platform", "Headless")
    systemProperty("prism.order", "sw")
    systemProperty("prism.text", "t2k")
}

tasks.test {
    // the documentation screenshot generator is tagged and has its own task: it is not part of `check`
    useJUnitPlatform {
        excludeTags("screenshots")
    }
    headlessFx()
}

// Regenerates the documentation screenshots (docs/images/{uk,en}) with headless TestFX; not part of `check`:
//   ./gradlew :app:screenshots
tasks.register<Test>("screenshots") {
    group = "documentation"
    description = "Regenerates the documentation screenshots in docs/images (headless, temporary data directory)"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("screenshots")
    }
    headlessFx()
    // no coverage agent: coverage is measured from the `test` task only
    extensions.configure<JacocoTaskExtension> { isEnabled = false }
    // a virtual screen larger than the 1440 x 900 window of the screenshots
    systemProperty("headless.geometry", "1920x1080")
    systemProperty("electrical.screenshots.dir", rootProject.layout.projectDirectory.dir("docs/images").asFile.absolutePath)
    // always run: the output is a set of files outside the build directory
    outputs.upToDateWhen { false }
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// the third-party licences, notices and the offline documentation ship inside the runtime image (and so in the jpackage output)
tasks.named("jlink") {
    dependsOn(offlineDocs)
    inputs.file(rootProject.layout.projectDirectory.file("LICENSE"))
    inputs.files(offlineDocs)
    doLast {
        copy {
            from(layout.projectDirectory.dir("src/packaging/legal"))
            from(rootProject.layout.projectDirectory.file("LICENSE")) { rename { "LICENSE.txt" } }
            into(jlink.imageDir.dir("legal"))
        }
        copyOfflineDocs(jlink.imageDir.get())
    }
}

// the installer step (--app-image) ignores --icon; only a resource named after the installer overrides the default icon
val appName = "Electrical"
val installerResourceDir = layout.buildDirectory.dir("jpackage-resources")
val installerResources = tasks.register<Sync>("installerResources") {
    from(layout.projectDirectory.file("src/packaging/icons/electrical-512.png")) { rename { "$appName.png" } }
    from(layout.projectDirectory.file("src/packaging/icons/electrical.ico")) { rename { "$appName.ico" } }
    into(installerResourceDir)
}
tasks.named("jpackage") { inputs.files(installerResources) }

jlink {
    options = jlinkOptions
    mergedModule {
        additive = true
        requires(unsupportedModule)
        requires(httpModule)
    }
    launcher {
        name = "electrical"
        jvmArgs = jvmOptions
    }
    jpackage {
        imageName = appName
        installerName = appName
        appVersion = project.version.toString()
        vendor = "Electrical"
        val icons = layout.projectDirectory.dir("src/packaging/icons")
        val operatingSystem = org.gradle.internal.os.OperatingSystem.current()
        when {
            // built and verified on Linux (needs dpkg-deb and fakeroot)
            operatingSystem.isLinux -> {
                installerType = "deb"
                imageOptions = listOf("--icon", icons.file("electrical-512.png").asFile.path)
                // with --app-image jpackage ignores --icon and writes the default Duke into lib/Electrical.png; only a
                // resource-dir file named like the application overrides it
                installerOptions = listOf("--resource-dir", installerResourceDir.get().asFile.path,
                        "--linux-package-name", "electrical", "--linux-shortcut",
                        "--linux-menu-group", "Office", "--description", "Electrical panel builder (offline)")
            }
            // configured only: needs a Windows host with the WiX Toolset
            operatingSystem.isWindows -> {
                installerType = "msi"
                imageOptions = listOf("--icon", icons.file("electrical.ico").asFile.path)
                // unverified: no Windows host here (Windows ships via the NSIS setup)
                installerOptions = listOf("--resource-dir", installerResourceDir.get().asFile.path,
                        "--win-menu", "--win-shortcut", "--win-dir-chooser", "--win-per-user-install")
            }
            // configured only: needs a macOS host; add --icon with an .icns made by iconutil from the PNGs there
            operatingSystem.isMacOsX -> {
                installerType = "dmg"
                installerOptions = listOf("--mac-package-name", "Electrical")
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Distribution beyond the host's own jpackage output (Linux host): a portable Linux AppImage and a Windows setup.exe.
// Needs network (downloads are SHA-256 verified and cached in build/downloads) and a running Docker daemon: makensis and
// appimagetool run in throwaway containers (no network, the invoking user, project mounted read-only) of a small local
// image built once from src/packaging/docker/Dockerfile. jpackage cannot target Windows from Linux, and the host JDK
// (Ubuntu) is linked against system libraries that older distributions lack, so BOTH the Windows and the AppImage
// runtimes are cross-linked by the host's jlink from the Eclipse Temurin jmods of the target platform (which bundle
// their own libjpeg, lcms, harfbuzz, freetype) and the Gluon JavaFX jmods.
// ---------------------------------------------------------------------------------------------------------------------

/** Deletes [dir] even when it holds read-only files or directories (the legal files of the jmods are 0444). */
fun forceDelete(dir: File) {
    if (!dir.exists()) return
    dir.walkTopDown().forEach { it.setWritable(true) }
    dir.deleteRecursively()
}

fun sha256Hex(digest: MessageDigest) = digest.digest().joinToString("") { "%02x".format(it) }

/** Registers a task that downloads [source] to [target] unless it is already there with the pinned [checksum]. */
fun registerDownload(taskName: String, taskDescription: String, source: String, checksum: Provider<String>,
                     target: Provider<RegularFile>) = tasks.register(taskName) {
    description = taskDescription
    inputs.property("url", source)
    inputs.property("sha256", checksum)
    outputs.file(target)
    doLast {
        val file = target.get().asFile
        fun digestOf(f: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { input ->
                val buffer = ByteArray(65536)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            return sha256Hex(digest)
        }
        if (file.exists() && digestOf(file) == checksum.get()) return@doLast
        file.parentFile.mkdirs()
        val temp = File(file.parentFile, file.name + ".part")
        val digest = MessageDigest.getInstance("SHA-256")
        val connection = uri(source).toURL().openConnection()
        connection.connectTimeout = 30_000
        connection.readTimeout = 60_000
        DigestInputStream(connection.getInputStream(), digest).use { input -> temp.outputStream().use { input.copyTo(it) } }
        val actual = sha256Hex(digest)
        if (actual != checksum.get()) {
            temp.delete()
            throw GradleException("SHA-256 mismatch for $source: expected ${checksum.get()} but got $actual; check the pinned checksum")
        }
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
}

val appVersion = project.version.toString()
val downloads = layout.buildDirectory.dir("downloads")
val distDir = layout.buildDirectory.dir("dist")
val packagingImage = libs.versions.packaging.image.get()
val packagingSources = layout.projectDirectory.dir("src/packaging")
val moduleLaunchArgs = (jvmOptions + listOf("-m", "app.electrical.app/app.electrical.app.ElectricalApp")).joinToString(" ")

// --- Docker image for makensis / appimagetool ------------------------------------------------------------------------

val dockerfile = packagingSources.file("docker/Dockerfile")
val packagingImageTag = provider {
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(dockerfile.asFile.readBytes())
    digest.update(packagingImage.toByteArray())
    "electrical-packaging:" + sha256Hex(digest).take(12)
}

val packagingDockerImage = tasks.register("packagingDockerImage") {
    description = "Builds the local packaging image (nsis + file on the pinned Debian base) unless its tag already exists"
    inputs.file(dockerfile)
    inputs.property("base", packagingImage)
    doLast {
        val tag = packagingImageTag.get()
        val exists = ProcessBuilder("docker", "image", "inspect", tag).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor() == 0
        if (exists) return@doLast
        val build = ProcessBuilder("docker", "build", "--build-arg", "BASE=$packagingImage", "-t", tag,
                "-f", dockerfile.asFile.path, dockerfile.asFile.parent).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.INHERIT).start().waitFor()
        check(build == 0) { "docker build of $tag failed (is the Docker daemon running? sudo systemctl start docker)" }
    }
}

/** Declares what the packaging container contributes to the up-to-date check of [task]. */
fun packagingInputs(task: Task) {
    task.dependsOn(packagingDockerImage)
    task.inputs.file(dockerfile)
    task.inputs.property("packagingImage", packagingImage)
}

/**
 * Runs [script] (a POSIX shell script; arguments are "$@") in a throwaway container: no network, as the invoking
 * user, the project at /app read-only, the downloads at /downloads read-only and only [distDir] writable (/out).
 */
fun Project.dockerRun(script: String, args: List<String>): List<String> {
    fun id(option: String) = providers.exec { commandLine("id", option) }.standardOutput.asText.get().trim()
    return listOf("docker", "run", "--rm", "--network", "none", "-u", "${id("-u")}:${id("-g")}", "-e", "HOME=/tmp",
            "-v", "${projectDir.absolutePath}:/app:ro", "-v", "${downloads.get().asFile.absolutePath}:/downloads:ro",
            "-v", "${distDir.get().asFile.absolutePath}:/out", "-w", "/app", packagingImageTag.get(),
            "sh", "-ec", script, "sh") + args
}

// --- Cross-linked runtimes (Windows and Linux) -------------------------------------------------------------------------

val temurinJmodsVersion = libs.versions.temurin.jmods.version.get()
// the modules of the Linux jlink image: the application, jdk.unsupported (PDFBox) and what the image resolves through
// "requires static" (java.sql, which brings java.transaction.xa, and jdk.jfr), plus the update check's HTTPS modules
val crossModules = listOf("app.electrical.app", unsupportedModule, "java.sql", "jdk.jfr", httpModule)

val checkHostJlink = tasks.register("checkHostJlink") {
    description = "Fails early when the host JDK's jlink is not exactly the version of the pinned Temurin jmods"
    val runtimeVersion = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
            .map { it.metadata.javaRuntimeVersion }
    inputs.property("hostVersion", runtimeVersion)
    inputs.property("jmodsVersion", temurinJmodsVersion)
    doLast {
        val host = runtimeVersion.get()
        if (host != temurinJmodsVersion && !host.startsWith("$temurinJmodsVersion-"))
            throw GradleException("The host JDK is $host but the pinned Temurin jmods are $temurinJmodsVersion: jlink needs " +
                    "jmods of exactly the host's version. Update temurin-jmods-version and the two temurin-jmods-*-sha256 " +
                    "pins in gradle/libs.versions.toml (or install the matching JDK).")
    }
}

/** Cross-links a runtime image of another platform with the host's jlink from that platform's JDK and JavaFX jmods. */
fun registerCrossRuntime(taskName: String, platform: String, jdkArchive: String, jdkTree: (File) -> FileTree, javafxArchive: String,
                         output: Provider<Directory>, downloadTasks: List<TaskProvider<Task>>) = tasks.register<Exec>(taskName) {
    group = "distribution"
    description = "Cross-links the $platform x64 runtime image (jlink of the host JDK + $platform JDK and JavaFX jmods)"
    // prepareModulesDir builds the modular application jars and the merged PDFBox module in build/jlinkbase/jlinkjars
    dependsOn("prepareModulesDir", checkHostJlink, offlineDocs)
    dependsOn(downloadTasks)
    val jmodsRoot = layout.buildDirectory.dir("$platform/jmods")
    val appModules = layout.buildDirectory.dir("$platform/modules")
    val jlinkTool = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
            .map { it.metadata.installationPath.file("bin/jlink").asFile.absolutePath }
    val legal = layout.projectDirectory.dir("src/packaging/legal")
    inputs.files(downloads.map { it.file(jdkArchive) }, downloads.map { it.file(javafxArchive) })
    inputs.dir(layout.buildDirectory.dir("jlinkbase/jlinkjars"))
    inputs.dir(legal)
    inputs.files(offlineDocs)
    inputs.file(rootProject.layout.projectDirectory.file("LICENSE"))
    inputs.property("modules", crossModules)
    inputs.property("jlinkOptions", jlinkOptions)
    inputs.property("jmodsVersion", temurinJmodsVersion)
    outputs.dir(output)
    doFirst {
        forceDelete(jmodsRoot.get().asFile)
        forceDelete(appModules.get().asFile)
        forceDelete(output.get().asFile)
        copy {
            from(jdkTree(downloads.get().file(jdkArchive).asFile))
            into(jmodsRoot.get().dir("jdk"))
        }
        copy {
            from(zipTree(downloads.get().file(javafxArchive)))
            into(jmodsRoot.get().dir("javafx"))
        }
        // the application and its libraries, without the JavaFX jars of the host (this platform's JavaFX comes from its jmods)
        copy {
            from(layout.buildDirectory.dir("jlinkbase/jlinkjars"))
            exclude("javafx-*")
            into(appModules)
        }
        // each archive holds one directory (jdk-<version>-jmods, javafx-jmods-<version>) with the .jmod files
        val modulePath = listOf(jmodsRoot.get().dir("jdk"), jmodsRoot.get().dir("javafx"))
                .map { root -> root.asFile.listFiles { f -> f.isDirectory }.single().absolutePath } + appModules.get().asFile.absolutePath
        commandLine(listOf(jlinkTool.get(), "--module-path", modulePath.joinToString(File.pathSeparator),
                "--add-modules", crossModules.joinToString(",")) + jlinkOptions + listOf("--output", output.get().asFile.absolutePath))
    }
    doLast {
        copy {
            from(legal)
            from(rootProject.layout.projectDirectory.file("LICENSE")) { rename { "LICENSE.txt" } }
            into(output.get().dir("legal"))
        }
        copyOfflineDocs(output.get())
        forceDelete(jmodsRoot.get().asFile)
        forceDelete(appModules.get().asFile)
    }
}

val jmodsBuild = temurinJmodsVersion.replace('+', '_')
fun jdkJmodsUrl(file: String) = "https://github.com/adoptium/temurin25-binaries/releases/download/jdk-${temurinJmodsVersion.replace("+", "%2B")}/$file"
fun javafxJmodsUrl(file: String) = "https://download2.gluonhq.com/openjfx/$javafxVersion/$file"

// --- Windows ---------------------------------------------------------------------------------------------------------

val windowsJdkFile = "OpenJDK25U-jmods_x64_windows_hotspot_$jmodsBuild.zip"
val windowsJavafxFile = "openjfx-${javafxVersion}_windows-x64_bin-jmods.zip"

val downloadWindowsJdkJmods = registerDownload("downloadWindowsJdkJmods", "Downloads the Eclipse Temurin Windows x64 jmods (same version as the host JDK)",
        jdkJmodsUrl(windowsJdkFile), libs.versions.temurin.jmods.windows.sha256, downloads.map { it.file(windowsJdkFile) })
downloadWindowsJdkJmods { dependsOn(checkHostJlink) }

val downloadWindowsJavafxJmods = registerDownload("downloadWindowsJavafxJmods", "Downloads the JavaFX Windows x64 jmods (Gluon)",
        javafxJmodsUrl(windowsJavafxFile), libs.versions.javafx.jmods.windows.sha256, downloads.map { it.file(windowsJavafxFile) })

val windowsRuntimeDir = layout.buildDirectory.dir("windows/runtime")
val windowsRuntime = registerCrossRuntime("windowsRuntime", "windows", windowsJdkFile, { zipTree(it) }, windowsJavafxFile,
        windowsRuntimeDir, listOf(downloadWindowsJdkJmods, downloadWindowsJavafxJmods))

/** A four-part numeric version for the Windows version resource: qualifiers are stripped, missing parts are 0. */
fun fileVersion(version: String): String {
    val numbers = version.substringBefore('-').substringBefore('+').split('.').map { it.takeWhile(Char::isDigit).ifEmpty { "0" } }
    return (numbers.take(4) + List(maxOf(0, 4 - numbers.size)) { "0" }).joinToString(".")
}

val windowsInstaller = tasks.register<Exec>("windowsInstaller") {
    group = "distribution"
    description = "Builds the Windows per-user setup (NSIS in a Docker container) -> build/dist/Electrical-Setup-<version>.exe"
    dependsOn(windowsRuntime)
    packagingInputs(this)
    val setup = distDir.map { it.file("Electrical-Setup-$appVersion.exe") }
    inputs.dir(windowsRuntimeDir)
    inputs.dir(packagingSources.dir("windows"))
    inputs.dir(packagingSources.dir("icons"))
    inputs.file(rootProject.layout.projectDirectory.file("LICENSE"))
    inputs.property("version", appVersion)
    inputs.property("launchArgs", moduleLaunchArgs)
    outputs.file(setup)
    doFirst {
        delete(setup)
        distDir.get().asFile.mkdirs()
        // the licence page: the project licence, then the third-party notices
        layout.buildDirectory.file("windows/license-page.txt").get().asFile.writeText(
                rootProject.file("LICENSE").readText() + "\n\n----------------------------------------\n\n" +
                        windowsRuntimeDir.get().asFile.resolve("legal/third-party/THIRD-PARTY.txt").readText())
        commandLine(project.dockerRun("makensis -V2 -INPUTCHARSET UTF8 \"$@\" /app/src/packaging/windows/electrical.nsi", listOf(
                "-DVERSION=$appVersion",
                "-DVI_VERSION=${fileVersion(appVersion)}",
                "-DOUT_FILE=/out/${setup.get().asFile.name}",
                "-DRUNTIME_DIR=/app/build/windows/runtime",
                "-DICON_FILE=/app/src/packaging/icons/electrical.ico",
                "-DLICENSE_FILE=/app/build/windows/license-page.txt",
                "-DLAUNCH_ARGS=$moduleLaunchArgs")))
    }
}

// --- Linux AppImage ----------------------------------------------------------------------------------------------------

val linuxJdkFile = "OpenJDK25U-jmods_x64_linux_hotspot_$jmodsBuild.tar.gz"
val linuxJavafxFile = "openjfx-${javafxVersion}_linux-x64_bin-jmods.zip"

val downloadLinuxJdkJmods = registerDownload("downloadLinuxJdkJmods", "Downloads the Eclipse Temurin Linux x64 jmods (same version as the host JDK)",
        jdkJmodsUrl(linuxJdkFile), libs.versions.temurin.jmods.linux.sha256, downloads.map { it.file(linuxJdkFile) })
downloadLinuxJdkJmods { dependsOn(checkHostJlink) }

val downloadLinuxJavafxJmods = registerDownload("downloadLinuxJavafxJmods", "Downloads the JavaFX Linux x64 jmods (Gluon)",
        javafxJmodsUrl(linuxJavafxFile), libs.versions.javafx.jmods.linux.sha256, downloads.map { it.file(linuxJavafxFile) })

val linuxRuntimeDir = layout.buildDirectory.dir("linux/runtime")
val linuxRuntime = registerCrossRuntime("linuxRuntime", "linux", linuxJdkFile, { tarTree(resources.gzip(it)) }, linuxJavafxFile,
        linuxRuntimeDir, listOf(downloadLinuxJdkJmods, downloadLinuxJavafxJmods))

val appimagetoolFile = "appimagetool-x86_64.AppImage"
val appimageRuntimeFile = "runtime-x86_64"

val downloadAppimagetool = registerDownload("downloadAppimagetool", "Downloads appimagetool",
        "https://github.com/AppImage/appimagetool/releases/download/${libs.versions.appimagetool.version.get()}/$appimagetoolFile",
        libs.versions.appimagetool.sha256, downloads.map { it.file(appimagetoolFile) })

val downloadAppimageRuntime = registerDownload("downloadAppimageRuntime", "Downloads the AppImage type 2 runtime (pinned, so appimagetool needs no network of its own)",
        "https://github.com/AppImage/type2-runtime/releases/download/${libs.versions.appimage.runtime.version.get()}/$appimageRuntimeFile",
        libs.versions.appimage.runtime.sha256, downloads.map { it.file(appimageRuntimeFile) })

val appDir = layout.buildDirectory.dir("appimage/AppDir")

val appDirTask = tasks.register<Sync>("appDir") {
    description = "Assembles the AppDir: the Linux runtime, AppRun (starts runtime/bin/java), the desktop entry and the icon"
    dependsOn(linuxRuntime)
    into(appDir)
    inputs.property("launchArgs", moduleLaunchArgs)
    // the copied runtime keeps the read-only mode of the jmods' files: clear the old AppDir first so it can be rewritten
    doFirst { forceDelete(appDir.get().asFile) }
    from(linuxRuntimeDir) { into("runtime") }
    from(packagingSources.dir("linux")) {
        include("AppRun")
        filter { it.replace("@LAUNCH_ARGS@", moduleLaunchArgs) }
        filePermissions { unix("rwxr-xr-x") }
    }
    from(packagingSources.dir("linux")) { include("electrical.desktop") }
    from(packagingSources.file("icons/electrical-256.png")) { rename { "electrical.png" } }
    from(packagingSources.file("icons/electrical-256.png")) { rename { ".DirIcon" } }
}

val appImage = tasks.register<Exec>("appImage") {
    group = "distribution"
    description = "Builds the Linux AppImage (appimagetool in a Docker container) -> build/dist/Electrical-<version>-x86_64.AppImage"
    dependsOn(appDirTask, downloadAppimagetool, downloadAppimageRuntime)
    packagingInputs(this)
    val image = distDir.map { it.file("Electrical-$appVersion-x86_64.AppImage") }
    inputs.dir(appDir)
    inputs.files(downloads.map { it.file(appimagetoolFile) }, downloads.map { it.file(appimageRuntimeFile) })
    outputs.file(image)
    doFirst {
        delete(image)
        distDir.get().asFile.mkdirs()
        val script = """
            cp /downloads/$appimagetoolFile /tmp/appimagetool
            chmod +x /tmp/appimagetool
            /tmp/appimagetool --appimage-extract-and-run --runtime-file /downloads/$appimageRuntimeFile "$@"
        """.trimIndent()
        commandLine(project.dockerRun(script, listOf("/app/build/appimage/AppDir", "/out/${image.get().asFile.name}")))
    }
}

// --- Everything ----------------------------------------------------------------------------------------------------

tasks.register("dist") {
    group = "distribution"
    description = "Builds the .deb, the AppImage and the Windows setup (each with the offline documentation) and SHA256SUMS.txt into build/dist (fails unless the asset names match the updater contract)"
    dependsOn("jpackage", appImage, windowsInstaller, offlineDocs)
    doLast {
        copy {
            from(layout.buildDirectory.dir("jpackage")) { include("electrical_${appVersion}_*.deb") }
            into(distDir)
        }
        // old versions and the checksum list of an earlier build do not belong next to the new files
        distDir.get().asFile.listFiles()?.filter { it.isFile && (it.name == "SHA256SUMS.txt" || !it.name.contains(appVersion)) }
                ?.forEach { it.delete() }
        // checksums of exactly the three distribution files, in `sha256sum` format, sorted by plain string order
        val files = distDir.get().asFile.listFiles()?.filter { it.isFile }.orEmpty().sortedBy { it.name }
        val expected = listOf(
            "the .deb" to files.filter { it.name.endsWith(".deb") },
            "the AppImage" to files.filter { it.name.endsWith(".AppImage") },
            "Electrical-Setup-$appVersion.exe" to files.filter { it.name == "Electrical-Setup-$appVersion.exe" })
        val problems = expected.filter { it.second.size != 1 }.map { "${it.first} (found ${it.second.size})" }
        // the updater looks the files up by these exact names (docs/*/dev/releasing.md, "The updater contract")
        val names = listOf("electrical_${appVersion}_amd64.deb", "Electrical-$appVersion-x86_64.AppImage", "Electrical-Setup-$appVersion.exe")
        val missing = names.filter { name -> files.none { it.name == name } }
        if (problems.isNotEmpty() || files.size != 3 || missing.isNotEmpty()) {
            throw GradleException("build/dist must hold exactly the .deb, the AppImage and Electrical-Setup-$appVersion.exe " +
                    "with the names $names; problems: ${problems.joinToString(", ").ifEmpty { "none" }}; " +
                    "missing: $missing; files: ${files.map { it.name }}")
        }
        val sums = files.joinToString("") { file ->
            val digest = MessageDigest.getInstance("SHA-256")
            DigestInputStream(file.inputStream(), digest).use { it.copyTo(OutputStream.nullOutputStream()) }
            "${sha256Hex(digest)}  ${file.name}\n"
        }
        val sumsFile = distDir.get().file("SHA256SUMS.txt").asFile
        sumsFile.writeText(sums)
        if (!sumsFile.isFile) throw GradleException("SHA256SUMS.txt was not written")
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Version line of the main window: the project version and the short git commit (empty when git or the repository is
// unavailable, e.g. a source archive) are written into a generated resource on the class path.
// ---------------------------------------------------------------------------------------------------------------------

val gitCommit = providers.provider {
    try {
        providers.exec {
            commandLine("git", "rev-parse", "--short", "HEAD")
            workingDir = rootProject.projectDir
            isIgnoreExitValue = true
        }.standardOutput.asText.get().trim()
    } catch (e: Exception) {
        ""
    }
}

val generateVersion = tasks.register("generateVersion") {
    description = "Writes the version and the short git commit into the version.properties resource"
    val versionText = project.version.toString()
    val output = layout.buildDirectory.file("generated/resources/version/app/electrical/app/version.properties")
    inputs.property("version", versionText)
    val commit = gitCommit
    inputs.property("commit", commit)
    outputs.file(output)
    doLast {
        val file = output.get().asFile
        file.parentFile.mkdirs()
        file.writeText("version=$versionText\ncommit=${commit.get()}\n")
    }
}

sourceSets.main {
    resources.srcDir(generateVersion.map { layout.buildDirectory.dir("generated/resources/version") })
}
