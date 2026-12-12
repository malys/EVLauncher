plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.evsuite.launcher"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.evsuite.launcher"
        minSdk = 28
        targetSdk = 34
        versionCode = 28
        versionName = "2.11.0"
    }

    // Signed with the SAME platform keystore as the rest of the EVSuite (EVProfile,
    // EVTasker). The launcher claims no privileged permission of its own — the shared key
    // is what makes the suite one installable set, and it is what the manual download
    // signature check compares an incoming APK against.
    val keystorePath = System.getenv("EV_KEYSTORE") ?: (project.findProperty("evsuite.keystore") as String?)
    signingConfigs {
        if (keystorePath != null && file(keystorePath).exists()) {
            create("platform") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("EV_KEYSTORE_PASSWORD") ?: (project.findProperty("evsuite.keystore.password") as String?)
                keyAlias = System.getenv("EV_KEY_ALIAS") ?: (project.findProperty("evsuite.key.alias") as String?) ?: "platform"
                keyPassword = System.getenv("EV_KEY_PASSWORD") ?: (project.findProperty("evsuite.key.password") as String?)
            }
        }
    }

    // Distribution channels (mirrors EVTasker / EVProfile / ABRP):
    // Both channels have no self-updater and no privileged installer. The EVSuite screen
    // may check releases and export a verified APK only after explicit user actions.
    flavorDimensions += "channel"
    productFlavors {
        create("stable") {
            dimension = "channel"
        }
        create("unstable") {
            dimension = "channel"
            applicationIdSuffix = ".unstable"
            // Package Installer orders updates by versionCode. Keep the rolling build
            // number in it as well as versionName so Android sees each build as an upgrade.
            versionCode = defaultConfig.versionCode!! * 100_000 +
                (project.findProperty("unstableBuild")?.toString()?.toIntOrNull() ?: 0)
            // Version stays numerically comparable for Android ("1.5.0.42-unstable"):
            // the CI passes -PunstableBuild=<n>; 0 locally.
            versionName = "${defaultConfig.versionName}.${project.findProperty("unstableBuild") ?: "0"}"
            versionNameSuffix = "-unstable"
        }
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            // R8 on: fewer classes to load at every boot of the head unit. The launcher uses
            // no reflection; EVHardware ships its own keep rules.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfigs.findByName("platform")?.let { signingConfig = it }
        }
        debug {
            signingConfigs.findByName("platform")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

// Prints the unstable versionName so the unstable workflow can name the APK asset
// numerically comparable ("EVLauncher-unstable-1.5.0.42.apk"). The pre-release itself
// is always tagged "unstable" and overwritten, so the asset name carries the version.
tasks.register("printUnstableVersion") {
    doLast {
        println("${android.defaultConfig.versionName}.${project.findProperty("unstableBuild") ?: "0"}")
    }
}

dependencies {
    // Read-only vehicle telemetry. The launcher never touches android.car itself: every
    // vehicle value on the Vehicle page comes through EVHardware's typed nullable API.
    implementation(project(":evhardware"))

    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    implementation(libs.recyclerview)
    implementation(libs.viewpager2)
    implementation("com.google.zxing:core:3.5.3")

    testImplementation(libs.junit)
}
