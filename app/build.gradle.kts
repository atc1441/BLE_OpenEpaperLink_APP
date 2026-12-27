plugins {
    id("com.android.application")
}

android {
    namespace = "de.atc1441.oepllink"
    compileSdk {
        version = release(37) { minorApiLevel = 0 }
    }

    defaultConfig {
        applicationId = "de.atc1441.oepllink"
        minSdk = 26
        targetSdk = 36
        // The build server hands these in, so a published build climbs with every run
        // without anything in the tree being rewritten. A local build is 1 / "1.0", which
        // is what it should be: a build nobody published.
        versionCode = (System.getenv("OEPL_VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("OEPL_VERSION_NAME") ?: "1.0"
        vectorDrawables.useSupportLibrary = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Where the release key comes from. The environment first, because that is how the
    // build server hands it over without it ever being written down in the tree; a system
    // property as the fallback, for building a signed copy by hand. No key, no signing
    // config - the build then produces an unsigned APK rather than failing, which is what
    // somebody who only wants to read the code should get.
    val keystorePath: String? = System.getenv("OEPL_KEYSTORE")
        ?: System.getProperty("oepl_store_file")

    signingConfigs {
        create("own") {
            if (keystorePath != null) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("OEPL_KEYSTORE_PASSWORD")
                    ?: System.getProperty("oepl_store_password")
                keyAlias = System.getenv("OEPL_KEY_ALIAS")
                    ?: System.getProperty("oepl_key_alias")
                keyPassword = System.getenv("OEPL_KEY_PASSWORD")
                    ?: System.getProperty("oepl_key_password")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePath != null) {
                signingConfig = signingConfigs.getByName("own")
            }
        }
    }

    packaging {
        resources.excludes += setOf("META-INF/*.kotlin_module", "DebugProbesKt.bin")
    }

    buildFeatures {
        buildConfig = true
        viewBinding = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.1")
    implementation("androidx.preference:preference:1.2.1")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.work:work-runtime:2.10.0")
    implementation("androidx.localbroadcastmanager:localbroadcastmanager:1.1.0")
    // The QR card encodes the code itself rather than fetching a picture of one, and the feed
    // card has to read somebody else's XML, which is never as clean as a parser would like.
    implementation("com.google.zxing:core:3.5.3")
    implementation("org.jsoup:jsoup:1.18.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
}
