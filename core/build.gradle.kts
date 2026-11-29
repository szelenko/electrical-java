plugins {
    `java-library`
}

dependencies {
    implementation(libs.jackson.databind)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    // Shared fixtures live in <repo root>/shared/fixtures, next to java/.
    systemProperty("electrical.fixtures.dir", rootDir.parentFile.resolve("shared/fixtures").absolutePath)
}
