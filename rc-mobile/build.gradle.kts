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
        versionCode = 1
        versionName = "0.1.0"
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
