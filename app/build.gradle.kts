import com.android.build.api.artifact.SingleArtifact

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

/**
 * Fully-offline guarantee: fails the build if the final manifest requests
 * network/advertising access or if any networking, analytics or tracking library is added.
 */
abstract class VerifyOfflineTask : DefaultTask() {
    @get:InputFile
    abstract val manifest: RegularFileProperty

    @get:Input
    abstract val dependencies: ListProperty<String>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun verify() {
        val forbiddenPermissions = listOf(
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_WIFI_STATE",
            "android.permission.CHANGE_NETWORK_STATE",
            "android.permission.CHANGE_WIFI_STATE",
            "com.google.android.gms.permission.AD_ID",
            "android.permission.ACCESS_ADSERVICES_AD_ID",
            "android.permission.ACCESS_ADSERVICES_ATTRIBUTION",
            "android.permission.ACCESS_ADSERVICES_TOPICS",
        )
        val forbiddenLibraries = listOf(
            "okhttp", "retrofit", "ktor", "volley", "cronet", "coil-network",
            "firebase", "play-services", "gms", "crashlytics", "analytics",
            "sentry", "bugsnag", "appcenter", "mixpanel", "amplitude", "segment",
            "facebook", "appsflyer", "adjust", "onesignal", "admob", "ads-",
        )
        val manifestText = manifest.get().asFile.readText()
        val badPermissions = forbiddenPermissions.filter { "android:name=\"$it\"" in manifestText }
        val badLibraries = dependencies.get().filter { dep ->
            forbiddenLibraries.any { dep.lowercase().contains(it) }
        }
        val problems = badPermissions.map { "Forbidden permission: $it" } +
            badLibraries.map { "Forbidden library: $it" }
        if (problems.isNotEmpty()) {
            throw GradleException("La app debe ser 100 % local.\n" + problems.joinToString("\n"))
        }
        report.get().asFile.writeText(
            "OK: sin permisos de red y ${dependencies.get().size} dependencias revisadas.\n" +
                dependencies.get().sorted().joinToString("\n"),
        )
    }
}

androidComponents {
    onVariants { variant ->
        val cap = variant.name.replaceFirstChar { it.uppercase() }
        val verify = tasks.register<VerifyOfflineTask>("verify${cap}Offline") {
            manifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            dependencies.set(provider {
                configurations.getByName("${variant.name}RuntimeClasspath")
                    .incoming.resolutionResult.allComponents
                    .map { it.id.displayName }
            })
            report.set(layout.buildDirectory.file("offline-check/${variant.name}.txt"))
        }
        tasks.matching { it.name == "assemble$cap" || it.name == "bundle$cap" }
            .configureEach { dependsOn(verify) }
    }
}

android {
    namespace = "dev.androidstorage.explorer"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.androidstorage.explorer"
        minSdk = 30
        targetSdk = 37
        versionCode = 3
        versionName = "1.2"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed with the local debug key so it can be installed directly.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    androidResources {
        // Lets users pick the app language in Android settings (Android 13+).
        generateLocaleConfig = true
        // Only ship the languages the app is translated into.
        localeFilters += listOf("en", "es")
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-video:3.6.3")
}
