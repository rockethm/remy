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
        versionCode = 11
        versionName = "0.1.10"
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

/** Fails the build when a library adds a permission that the app's own manifest doesn't ask for. */
abstract class CheckPermissions : DefaultTask() {
    @get:InputFile abstract val own: RegularFileProperty
    @get:InputFile abstract val merged: RegularFileProperty
    @get:Input abstract val id: Property<String>
    @get:OutputFile abstract val report: RegularFileProperty

    private fun RegularFileProperty.permissions() =
        Regex("<uses-permission[^>]*?android:name=\"([^\"]+)\"(?![^>]*tools:node=\"remove\")").findAll(get().asFile.readText()).map { it.groupValues[1] }.toSet()

    @TaskAction fun check() {
        val extra = merged.permissions().filterNot { it.startsWith(id.get()) } - own.permissions()
        if (extra.isNotEmpty()) throw GradleException("A library asks for: ${extra.joinToString()}")
        report.get().asFile.writeText(merged.permissions().joinToString("\n"))
    }
}

androidComponents.onVariants { variant ->
    val name = variant.name.replaceFirstChar { it.uppercase() }
    val check = tasks.register<CheckPermissions>("check${name}Permissions") {
        own = layout.projectDirectory.file("src/main/AndroidManifest.xml")
        merged = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        id = variant.applicationId
        report = layout.buildDirectory.file("reports/permissions/${variant.name}.txt")
    }
    tasks.matching { it.name == "package$name" || it.name == "bundle$name" }.configureEach { dependsOn(check) }
}

// The database layout of every version is kept in git, so that later versions can test moving old data over.
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
