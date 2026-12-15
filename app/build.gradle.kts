// Imported, not written out: in a build script `java` is Gradle's Java
// extension, so `java.util.Properties` doesn't resolve.
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

/*
 * The TV's Google sign-in (data/TvSignIn.kt) needs an OAuth client of the
 * type "TVs and Limited Input devices". Its ID and secret go in
 * local.properties, which never leaves this machine (it's in .gitignore):
 *
 *     glasscast.tvClientId=….apps.googleusercontent.com
 *     glasscast.tvClientSecret=GOCSPX-…
 *
 * Without them the TV simply doesn't offer sign-in.
 */
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

// Said at build time, so a build without the TV client isn't mistaken for a
// sign-in that doesn't work: without it the TV has no Sign in with Google.
if (localProperties.getProperty("glasscast.tvClientId").isNullOrBlank() ||
    localProperties.getProperty("glasscast.tvClientSecret").isNullOrBlank()
) {
    logger.warn(
        "GlassCast: glasscast.tvClientId / glasscast.tvClientSecret aren't both set in local.properties. " +
            "This build's TV won't offer Sign in with Google."
    )
}

android {
    namespace = "com.glasscast.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.glasscast.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 30
        versionName = "2.6.5"
        // Trimmed of spaces and quotes: a value pasted in quotes would reach
        // Google with them, and Google says the client doesn't exist.
        manifestPlaceholders["tvClientId"] = localProperties.getProperty("glasscast.tvClientId", "").trim().trim('"', '\'').trim()
        manifestPlaceholders["tvClientSecret"] = localProperties.getProperty("glasscast.tvClientSecret", "").trim().trim('"', '\'').trim()
    }

    buildTypes {
        release {
            // R8: strips unused code and optimizes what's left — inlining,
            // devirtualisation, removing Compose's debug paths. The biggest
            // single speed-up for a weak CPU like the Streamer's.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Debug's convenience without debug's brakes. A debuggable build keeps
        // runtime debugging hooks on and skips the optimizations Compose leans
        // on, so it can stutter where the real app wouldn't — judge smoothness
        // here, never in "debug". Signed with the debug key, so it installs from
        // Android Studio over the debug build with your data intact.
        // Build Variants panel → app → "fast".
        create("fast") {
            initWith(getByName("debug"))
            isDebuggable = false
            matchingFallbacks += listOf("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        // Most of media3-exoplayer is still marked @UnstableApi. Opting in once here
        // keeps the annotation noise out of every file that touches the player.
        freeCompilerArgs += "-opt-in=androidx.media3.common.util.UnstableApi"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    // The system output switcher behind the player's cast button — and the
    // same library a real Cast integration will need next.
    implementation(libs.androidx.mediarouter)
    // Google Cast: the Streamer, and any Chromecast or Cast speaker. media3-cast
    // supplies a Player that drives the receiver, so the session can swap to it
    // and every control — notification, lock screen, the app — keeps working.
    implementation(libs.androidx.media3.cast)
    implementation(libs.play.services.cast.framework)
    // Google Drive backups: Play services' AuthorizationClient hands out
    // tokens for Drive's app data folder (data/DriveBackup.kt). 21.4.0 is the
    // first with revokeAccess and clearToken.
    implementation(libs.play.services.auth)
    // Background checks for new episodes. WorkManager survives reboots and
    // respects Doze, which a hand-rolled alarm would not.
    implementation(libs.androidx.work.runtime)
    // Installs the Compose libraries' own baseline profiles, so their hot paths
    // are compiled ahead of time instead of warming up in the JIT — the first
    // minute of scrolling is where you'd otherwise feel it.
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.media3.common)

    implementation(libs.androidx.palette.ktx)

    implementation(libs.haze)
    implementation(libs.haze.materials)
}
