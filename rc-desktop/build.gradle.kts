plugins {
    application
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
    options.encoding = "UTF-8"
}

dependencies {
    implementation(project(":rc-protocol"))
    implementation(libs.jsvg)
    implementation(libs.qrcodegen)
    implementation(libs.jna.platform)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.test {
    useJUnitPlatform()
}

application {
    mainClass.set("com.ryuclick.desktop.RyuClickDesktop")
    // JNA llama a SendInput (código nativo): Java 22+ pide permitirlo de forma explícita.
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}
