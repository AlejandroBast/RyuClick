import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.ryuclick.mobile"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.ryuclick.mobile"
        minSdk = 26
        targetSdk = 37
        versionCode = 130
        versionName = "1.3.0"
    }

    // Llave de release fuera del repositorio (nunca se sube). Todas las versiones publicadas deben
    // firmarse con la misma llave o Android no instalará la actualización encima.
    val signingFile = file(
        System.getenv("RYUCLICK_SIGNING") ?: "${System.getProperty("user.home")}/.ryuclick/signing.properties")
    if (signingFile.exists()) {
        val props = Properties()
        signingFile.inputStream().use { props.load(it) }
        signingConfigs {
            create("release") {
                storeFile = file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
        buildTypes {
            getByName("release") {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    packaging {
        resources {
            // Los JAR de Bouncy Castle traen la misma licencia: se conserva una copia.
            pickFirsts += "META-INF/LICENSE.md"
            excludes += "META-INF/versions/*/OSGI-INF/MANIFEST.MF"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.all { it.useJUnitPlatform() }
    }
}

dependencies {
    implementation(project(":rc-protocol"))
    implementation(libs.zxing.embedded)
    implementation(libs.zxing.core)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}
