plugins {
    application
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
    options.encoding = "UTF-8"
}

dependencies {
    implementation(project(":rc-protocol"))
}

application {
    mainClass.set("com.ryuclick.desktop.RyuClickDesktop")
}
