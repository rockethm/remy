import com.android.build.api.artifact.SingleArtifact
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "remy.app"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "io.github.rockethm.remy"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }
    // Signs release builds when local.properties names a key. The key itself never goes into git.
    val local = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }
    val key = local.getProperty("signing.file")?.let { path ->
        signingConfigs.create("release") {
            storeFile = file(path)
            storePassword = local.getProperty("signing.password")
            keyAlias = local.getProperty("signing.alias")
            keyPassword = local.getProperty("signing.password")
        }
    }
    buildTypes {
        release {
            signingConfig = key
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Keeps Google's encrypted dependency list out of the APK, as F-Droid asks.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    implementation(project(":core"))
    implementation(libs.coroutines.android)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.activity.compose)
    implementation(libs.androidx.core)
    implementation(libs.room.runtime)
    implementation(libs.sqlite.framework)
    ksp(libs.room.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    debugImplementation(libs.compose.ui.test.manifest)
}

/** Fails the build when the finished app asks for network access, whoever added it. */
abstract class CheckOffline : DefaultTask() {
    @get:InputFile abstract val manifest: RegularFileProperty
    @get:OutputFile abstract val report: RegularFileProperty

    @TaskAction fun check() {
        val found = Regex("uses-permission[^>]*\"(android\\.permission\\.(?:INTERNET|ACCESS_NETWORK_STATE|ACCESS_WIFI_STATE|CHANGE_NETWORK_STATE))\"")
            .findAll(manifest.get().asFile.readText()).map { it.groupValues[1] }.toList()
        if (found.isNotEmpty()) throw GradleException("The app must stay offline, but its manifest asks for: ${found.joinToString()}")
        report.get().asFile.writeText("offline\n")
    }
}

androidComponents.onVariants { variant ->
    val name = variant.name.replaceFirstChar { it.uppercase() }
    val check = tasks.register<CheckOffline>("check${name}Offline") {
        manifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        report = layout.buildDirectory.file("reports/offline/${variant.name}.txt")
    }
    tasks.matching { it.name == "package$name" || it.name == "bundle$name" }.configureEach { dependsOn(check) }
}

// The database layout of every version is kept in git, so that later versions can test moving old data over.
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
