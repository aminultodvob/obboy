import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val ndk = "28.2.13676358"
val oldestAndroid = 26

/** The upload key lives outside this repository. Without it a release is built unsigned. See docs/store/RELEASE.md. */
val signing = System.getenv("OBBOY_SIGNING")?.let(::file)?.takeIf { it.exists() }?.let { f ->
    Properties().apply { f.inputStream().use(::load) }.also { it["file"] = f.resolveSibling(it.getProperty("keystore")).path }
}

android {
    namespace = "com.obboy.keyboard"
    compileSdk = 36
    ndkVersion = ndk

    defaultConfig {
        applicationId = "com.obboy.keyboard"
        minSdk = oldestAndroid
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        if (signing != null) create("upload") {
            storeFile = file(signing.getProperty("file"))
            storePassword = signing.getProperty("password")
            keyAlias = signing.getProperty("alias")
            keyPassword = signing.getProperty("password")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("upload")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    // For measuring on a phone: as fast as a release, but signed for tests, and with nothing renamed. See scripts/phone_test.sh.
    if (project.hasProperty("measure")) {
        buildTypes.create("measure") {
            initWith(buildTypes.getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
        }
        testBuildType = "measure"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Play would leave out Bangla on a phone set to English, but the app can be switched to it.
    bundle.language.enableSplit = false
    // The word files are read in place, straight from the package.
    androidResources.noCompress += "dict"
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all {
            it.systemProperty("java.library.path", rootDir.resolve("../core/target/debug").path)
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
            it.systemProperty("shots", rootDir.resolve("app/build/shots").path)
            // Lets a machine without direct access to Maven Central use a mirror.
            System.getenv("ROBOLECTRIC_REPO")?.let { u -> it.systemProperty("robolectric.dependency.repo.url", u) }
            it.maxHeapSize = "2g"
            it.setForkEvery(1)
            it.maxParallelForks = (Runtime.getRuntime().availableProcessors() * 3 / 4).coerceAtLeast(1)
            it.testLogging.quiet {
                events("failed")
                exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            }
        }
    }
    lint {
        warningsAsErrors = true
        // Newer versions exist whenever one is published; that must not break a build.
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "OldTargetApi", "NewerVersionAvailable")
    }
}

kotlin.compilerOptions {
    jvmTarget.set(JvmTarget.JVM_17)
    allWarningsAsErrors.set(true)
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}

// ---- The Rust core ----

val targets = mapOf(
    "arm64-v8a" to Pair("aarch64-linux-android", "aarch64-linux-android"),
    "armeabi-v7a" to Pair("armv7-linux-androideabi", "armv7a-linux-androideabi"),
    "x86_64" to Pair("x86_64-linux-android", "x86_64-linux-android"),
)
val coreDir = rootDir.resolve("../core")
val coreSources = fileTree(coreDir) {
    include("**/*.rs", "**/Cargo.toml", "Cargo.lock")
    exclude("target/**")
}

val buildCore = tasks.register("buildCore") { group = "build" }
targets.forEach { (abi, t) ->
    val (rust, clang) = t
    val one = tasks.register<Exec>("buildCore-$abi") {
        val linker = androidComponents.sdkComponents.ndkDirectory.map {
            it.asFile.resolve("toolchains/llvm/prebuilt").listFiles()!!.first()
                .resolve("bin/$clang$oldestAndroid-clang").path
        }
        val out = file("src/main/jniLibs/$abi/libobboy.so")
        val env = "CARGO_TARGET_${rust.uppercase().replace('-', '_')}"
        inputs.files(coreSources)
        outputs.file(out)
        workingDir = coreDir
        commandLine("cargo", "build", "--release", "--locked", "-p", "obboy-ffi", "--target", rust)
        doFirst { environment("${env}_LINKER", linker.get()) }
        doLast { coreDir.resolve("target/$rust/release/libobboy.so").copyTo(out, overwrite = true) }
    }
    buildCore.configure { dependsOn(one) }
}
tasks.named("preBuild") { dependsOn(buildCore) }

val hostCore = tasks.register<Exec>("buildHostCore") {
    workingDir = coreDir
    commandLine("cargo", "build", "--locked", "-p", "obboy-ffi")
}
tasks.withType<Test>().configureEach { dependsOn(hostCore) }
