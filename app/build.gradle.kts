import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

val generateZCabLauncherLogo by tasks.registering {
    val encodedLogo = layout.projectDirectory.file("src/main/assets/zcab_launcher_logo.b64")
    val generatedLogo = layout.buildDirectory.file("generated/zcabLauncherRes/drawable/zcab_launcher_logo.png")
    outputs.file(generatedLogo)
    doLast {
        val output = generatedLogo.get().asFile
        output.parentFile.mkdirs()
        output.writeBytes(Base64.getDecoder().decode(encodedLogo.asFile.readText().trim()))
    }
}

android {
    namespace = "com.zcab.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.zcab.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 133
        versionName = "12.13-complete-service-ui"
    }
    buildTypes { release { isMinifyEnabled = false } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

android.sourceSets.getByName("main").res.srcDir(layout.buildDirectory.dir("generated/zcabLauncherRes"))
tasks.named("preBuild").configure { dependsOn(generateZCabLauncherLogo) }

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.animation:animation")
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    testImplementation("junit:junit:4.13.2")
}
