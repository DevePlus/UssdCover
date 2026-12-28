import java.util.Properties

plugins { id("com.android.application") }

// Release signing lives outside the repository: put `ussdcover.signing=/path/signing.properties` in
// ~/.gradle/gradle.properties (keys: storeFile, password, alias). Without it, the debug key is used.
val signing = providers.gradleProperty("ussdcover.signing").orNull?.let { path ->
    Properties().apply { file(path).inputStream().use(::load) }
}

android {
    namespace = "ps.ussdcover"
    compileSdk = 36
    defaultConfig {
        applicationId = "ps.ussdcover"
        minSdk = 31
        targetSdk = 36
        versionCode = 4
        versionName = "1.2.1"
    }
    buildFeatures { buildConfig = true }
    signingConfigs {
        if (signing != null) create("release") {
            storeFile = file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("password")
            keyAlias = signing.getProperty("alias")
            keyPassword = signing.getProperty("password")
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug") }
    }
}

dependencies { testImplementation("junit:junit:4.13.2") }
