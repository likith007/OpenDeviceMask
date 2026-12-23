import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use(::load)
}

// Prefer gitignored keystore.properties locally; CI supplies the same values as
// environment variables so secrets never have to be written into the repo.
fun signingValue(property: String, envName: String): String? =
    keystoreProps.getProperty(property)?.takeIf { it.isNotBlank() }
        ?: System.getenv(envName)?.takeIf { it.isNotBlank() }

val releaseStorePath = signingValue("storeFile", "SIGNING_KEYSTORE_PATH")
val releaseKeyAlias = signingValue("keyAlias", "SIGNING_KEY_ALIAS")
val releaseStorePassword = signingValue("storePassword", "SIGNING_STORE_PASSWORD")
val releaseKeyPassword = signingValue("keyPassword", "SIGNING_KEY_PASSWORD")
val signingValues = listOf(releaseStorePath, releaseKeyAlias, releaseStorePassword, releaseKeyPassword)
val hasReleaseSigning = signingValues.all { it != null }
if (signingValues.any { it != null } && !hasReleaseSigning) {
    throw GradleException("Incomplete release signing configuration: provide all of storeFile/keyAlias/storePassword/keyPassword")
}
if (hasReleaseSigning && !rootProject.file(releaseStorePath!!).isFile) {
    throw GradleException("Release keystore not found: $releaseStorePath")
}

android {
    namespace = "io.github.likith007.opendevicemask"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "io.github.likith007.opendevicemask"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "1.2.2"
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    signingConfigs {
        create("release") {
            storeType = "PKCS12"
            if (hasReleaseSigning) {
                storeFile = rootProject.file(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += setOf("META-INF/LICENSE*", "META-INF/NOTICE*")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // Local unit tests (pure JVM logic: Randomizer, ConsistencyGuard, models)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20231013")

    // Modern libxposed API 101 (framework provides the hooking API at runtime).
    // The service library MUST be packaged: it provides XposedProvider (manifest +
    // class) and XposedServiceHelper, which receive the framework binder and expose
    // RemotePreferences. Without it, modern config sync silently stops working.
    compileOnly("io.github.libxposed:api:101.0.1")
    implementation("io.github.libxposed:service:101.0.0")

    // Legacy Xposed API 82 fallback (local compileOnly ABI stub)
    compileOnly(files("libs/xposed-api-82-stub.jar"))

    // UI: Material 3 Expressive Views + Spring Physics
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.dynamicanimation:dynamicanimation:1.1.0")
}
