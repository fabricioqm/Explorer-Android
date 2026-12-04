import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.BuiltArtifactsLoader
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

/** Optional release signing key, read from keystore.properties (never committed). */
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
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

/**
 * Keeps every release in one place: copies the APK to dist/Explorer-v<version>.apk
 * and lists the SHA-256 of every APK there in dist/SHA256SUMS.txt.
 */
abstract class DistApkTask : DefaultTask() {
    @get:InputFiles
    abstract val apkFolder: DirectoryProperty

    @get:Internal
    abstract val loader: Property<BuiltArtifactsLoader>

    @get:Input
    abstract val version: Property<String>

    @get:Internal
    abstract val distDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val apk = loader.get().load(apkFolder.get())?.elements?.singleOrNull()?.outputFile
            ?: throw GradleException("No APK found in ${apkFolder.get().asFile}")
        val dir = distDir.get().asFile.apply { mkdirs() }
        val target = File(dir, "Explorer-v${version.get()}.apk")
        // Never replaced: it may be the published release, and every build is signed slightly differently.
        if (target.exists()) {
            logger.lifecycle(
                "Kept dist/${target.name} (already there). New build: $apk\n" +
                    "To publish a new APK, raise versionName (or delete that file to replace it).",
            )
        } else {
            File(apk).copyTo(target)
            logger.lifecycle("APK: dist/${target.name}")
        }
        val sums = dir.listFiles { f -> f.extension == "apk" }.orEmpty().sortedBy { it.name }.joinToString("") { f ->
            val hash = MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
            "$hash  ${f.name}\n"
        }
        File(dir, "SHA256SUMS.txt").writeText(sums)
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

        if (variant.buildType == "release") {
            val dist = tasks.register<DistApkTask>("dist$cap") {
                apkFolder.set(variant.artifacts.get(SingleArtifact.APK))
                loader.set(variant.artifacts.getBuiltArtifactsLoader())
                version.set(variant.outputs.single().versionName.map { it ?: "unknown" })
                distDir.set(rootProject.layout.projectDirectory.dir("dist"))
            }
            tasks.matching { it.name == "assemble$cap" }.configureEach { finalizedBy(dist) }
        }
    }
}

android {
    namespace = "dev.androidstorage.explorer"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.androidstorage.explorer"
        minSdk = 30
        targetSdk = 37
        versionCode = 6
        versionName = "1.2.0"
    }

    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Uses the release key when keystore.properties exists, otherwise the local debug key.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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
