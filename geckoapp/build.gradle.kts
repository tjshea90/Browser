import java.io.File
import java.util.Properties
import java.util.zip.ZipFile
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Kestrel G: the same Kestrel UI / data / filter engine as :app, but pages are drawn by Firefox's engine (GeckoView) instead of the tablet's
// frozen Android System WebView (Chromium 74 on the owner's tablet cannot run current websites). Shared code = ../app/src/main (UI, data,
// shield, net); everything engine-specific is in this module's src/main. See BRIEF.md "Two builds, one repo".
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

val geckoVersion = "162.0.20261204170453"
// `-PgeckoAbi=x86` builds a debug APK for the x86 emulator; the tablet build is always armeabi-v7a.
val geckoAbi = (findProperty("geckoAbi") as String?) ?: "armeabi-v7a"
// LAB5 packaging switches (research/LAB5_PACKAGING.md):
//  -PomniStored=false (DEFAULT ON since alpha64) turns OFF the stored layout of assets/omni.ja. Stored = UNCOMPRESSED in the APK (it was deflated: 13.96 MB -> 14.51 MB, re-deflating a zip gains nothing). Gecko maps a stored entry
//                     straight from the APK (shared, evictable file pages); a deflated one has to be inflated into a private heap buffer in EVERY Gecko process that opens it. Measured by the pack lab run
//                     (same code, 4 builds): warm start -11 %, engine ready -12 %, memory after the page set -28 MB. tools/verify-apk.sh fails a build whose omni.ja is deflated.
//  -PlibsInApk=true   (OFF) native libraries stay uncompressed inside the APK (no extraction at install) instead of the legacy compressed-and-extracted layout: +65 MB download, no start-up or memory gain in the lab. Opt-in only.
val omniStored = (findProperty("omniStored") as String?) != "false"
val libsInApk = (findProperty("libsInApk") as String?) == "true"

// NL1 (research/REVIEW_2026-11-22_NEWLEVERS.md): Mozilla's "Web Compatibility Interventions" extension (webcompat@mozilla.org, MPL-2.0), the site fixes stock Firefox for Android carries and the engine itself does not.
// It is fetched at build time from Mozilla's Maven (only its assets are unpacked; the library's classes never enter the app), so no third-party code is committed. Keep the version at the engine's major (geckoVersion).
// The Remote Settings listener is replaced by an empty one: the interventions baked into the build are used and no new background traffic starts (they are renewed with the monthly engine bump).
val webcompatVersion = "162.0"
val webcompatAar: Configuration by configurations.creating { isTransitive = false; isCanBeConsumed = false }

abstract class PrepareWebcompat : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY) abstract val aar: ConfigurableFileCollection
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction fun unpack() {
        val root = out.get().asFile
        root.deleteRecursively()
        val prefix = "assets/extensions/webcompat/"
        val base = File(root, "webcompat").canonicalFile
        ZipFile(aar.singleFile).use { zip ->
            for (e in zip.entries().asSequence()) {
                if (e.isDirectory || !e.name.startsWith(prefix)) continue
                val rel = e.name.removePrefix(prefix)
                // build-time leftovers of Mozilla's tree, never read by the extension
                if (rel.contains("__pycache__") || rel.startsWith(".deps/") || rel.endsWith(".md") || rel.endsWith(".py") || rel.endsWith(".toml") || rel.endsWith(".mozbuild") || rel == "jar.mn" || rel == "intervention_schema.json") continue
                val f = File(base, rel).canonicalFile
                require(f.path.startsWith(base.path + File.separator)) { "unsafe path in the archive: ${e.name}" }
                f.parentFile.mkdirs()
                zip.getInputStream(e).use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            }
        }
        val listener = File(base, "lib/remote_settings_update_check.js")
        check(listener.isFile && File(base, "manifest.json").isFile && File(base, "run.js").isFile) { "feature-webcompat no longer has the expected layout: re-check research/REVIEW_2026-11-22_NEWLEVERS.md NL1" }
        listener.writeText("/* Kestrel: no Remote Settings listener (no new background traffic); the interventions baked into this build are used. See research/REVIEW_2026-11-22_NEWLEVERS.md NL1. */\nfunction listenForRemoteSettingsUpdates() {}\n")
        // YTC2 (owner 2026-11-20: "The player controls on YouTube ... pop up then disappear immediately", first seen after alpha75 brought this extension): Mozilla's three YouTube fixes (a back/forward timer patch, a
        // picture-in-picture fix and background playback) were written for stock Firefox for Android, which has picture-in-picture and a background-audio path; Kestrel has neither, and they change the page's own
        // `document.hidden`, `visibilitychange`, `window.outerWidth` and `exitFullscreen` on the most used video site. YouTube had never run with them before alpha75, so they stay out until proven harmless: their match
        // patterns are pointed at a host that does not exist (still a valid pattern, so the extension registers as before). Every other site keeps its fixes.
        val run = File(base, "run.js")
        var text = run.readText()
        var swapped = 0
        for (host in listOf("www.youtube.com", "m.youtube.com")) {
            val pattern = "\"*://$host/*\""
            swapped += text.split(pattern).size - 1
            text = text.replace(pattern, "\"*://${host.replace("youtube.com", "youtube.invalid")}/*\"")
        }
        check(swapped >= 3) { "the YouTube interventions are no longer where research/YTC2 expects them (found $swapped match patterns): re-check the exclusion" }
        run.writeText(text)
    }
}

val prepareWebcompat = tasks.register<PrepareWebcompat>("prepareWebcompat") {
    aar.from(webcompatAar)
    out.set(layout.buildDirectory.dir("generated/webcompat-assets"))
}

androidComponents {
    onVariants { variant -> variant.sources.assets?.addGeneratedSourceDirectory(prepareWebcompat, PrepareWebcompat::out) }
}

android {
    namespace = "app.kestrel.browser"   // shared sources and resources use app.kestrel.browser.R
    // GeckoView 160 and 161 are built against API 37 and its AAR refuses lower; AGP 8.13 only 'recommends' up to 36, hence suppressUnsupportedCompileSdk in gradle.properties.
    compileSdk { version = release(37) { minorApiLevel = 0 } }

    defaultConfig {
        applicationId = "app.kestrel.browser.gecko"  // installs BESIDE the WebView build (app.kestrel.browser)
        minSdk = 29
        targetSdk = 36
        versionCode = 272
        versionName = "0.3.0-alpha171"
        ndk { abiFilters += geckoAbi } // the tablet's userspace is 32-bit; only this engine build is bundled (~90 MB)
    }

    signingConfigs {
        create("kestrel") {
            storeFile = rootProject.file(keystoreProps.getProperty("storeFile") ?: "signing/dev/kestrel-dev.jks")
            storePassword = keystoreProps.getProperty("storePassword") ?: "kestrel-dev"
            keyAlias = keystoreProps.getProperty("keyAlias") ?: "kestrel-dev"
            keyPassword = keystoreProps.getProperty("keyPassword") ?: "kestrel-dev"
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        debug { applicationIdSuffix = ".debug"; versionNameSuffix = "-debug" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("kestrel")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    sourceSets.getByName("main") {
        res.srcDir("../app/src/main/res")
        assets.srcDir("../app/src/main/assets")
    }

    androidResources {
        if (omniStored) noCompress += "ja"
        // AUD10 F14: the old mini keyboard's word list (4.0 MB) and shape network (2.5 MB) stay in the repo (the vendored keyboard tests read them, KEYBOARD_PIN hashes them) but not in the APK:
        // the only reader (MiniNav.startGlideEngine) cannot run since the browser always types with Swoop (R44-6), and it already falls back to null when they are absent.
        // AGP's own default patterns are repeated first, so nothing else changes; tools/verify-apk.sh says whether they are really gone.
        ignoreAssetsPatterns += listOf("!.svn", "!.git", "!.ds_store", "!*.scc", ".*", "<dir>_*", "!CVS", "!thumbs.db", "!picasa.ini", "!*~", "!en.klx", "!swipe_encoder.bin")
    }

    packaging {
        // Compressed libs: the APK is ~92 MB instead of ~157 MB to download over the owner's metered hotspot; Android extracts them at install (extra ~135 MB on disk).
        jniLibs { useLegacyPackaging = !libsInApk }
        resources {
            excludes += setOf("kotlin/**", "META-INF/*.kotlin_module", "META-INF/*.version", "META-INF/com.android.tools/**", "DebugProbesKt.bin", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
        }
    }

    lint {
        abortOnError = false   // GeckoView brings its own lint noise; the WebView module keeps the strict gate
        checkReleaseBuilds = false
    }
}

kotlin {
    sourceSets.getByName("main").kotlin.srcDir("../app/src/main/kotlin") // shared UI / data / shield / net (engine-neutral)
    sourceSets.getByName("main").kotlin.srcDir("../shared-android/kotlin") // code the phone app (:courier) shares: the platform video converter
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
        freeCompilerArgs.addAll("-Xno-param-assertions", "-Xno-call-assertions", "-Xno-receiver-assertions")
    }
}

configurations.all {
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib-jdk7")
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib-jdk8")
    resolutionStrategy {
        // androidx.core 1.19.x (what GeckoView 160 and 161 declare, read from their module files 2026-11-24) requires AGP 9.1; 1.17.x is API-compatible for GeckoView's use and builds with AGP 8.13.
        force("androidx.core:core:1.17.0")
    }
}

// ANS52i (research/VIDEO_ACCEL_THIRDPARTY.md): Kestrel's own player runs on Media3 ExoPlayer. 1.11.1 is the version GeckoView 160's own POM names (the engine's HLS player is built on it and its classes already
// travel in the APK), so naming the two modules we call adds no second copy: keep this equal to what `./gradlew :geckoapp:dependencies` shows for media3 under GeckoView.
val media3Version = "1.11.1"

dependencies {
    implementation(project(":core"))
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    // LAB5: already inside the APK (GeckoView pulls it in at runtime: it installs the baseline profile 5 s after the first frame); declared so the app can read ProfileVerifier (has Android compiled this install with the profile yet? Health line `start art`)
    implementation("androidx.profileinstaller:profileinstaller:1.4.0")
    webcompatAar("org.mozilla.components:feature-webcompat:$webcompatVersion@aar")
    implementation("org.mozilla.geckoview:geckoview-$geckoAbi:$geckoVersion") {
        exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib")
        exclude(group = "com.google.android.gms") // WebAuthn via Google Play services: this tablet has none, and this project never depends on GMS
    }
}

// SPF1: the whole-app profile once more, where Android 16+ looks for it at EVERY install (assets/art-profile) and where the app itself finds it after an install by hand on the tablet (assets/speed). The script says how.
apply(from = rootProject.file("gradle/speed-profile.gradle"))
