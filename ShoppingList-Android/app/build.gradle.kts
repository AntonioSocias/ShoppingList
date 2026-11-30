plugins {
    alias(libs.plugins.android.application)
}

val shoppingListServerUrl = providers.gradleProperty("shoppingListServerUrl")
val shoppingListSyncEnabled = providers.gradleProperty("shoppingListSyncEnabled")
val shoppingListPollMs = providers.gradleProperty("shoppingListPollMs")

fun javaStringLiteral(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
        .replace("\r", "\\r").replace("\n", "\\n") + "\""

android {
    namespace = "com.example.shoppinglist"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.shoppinglist"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("boolean", "SHOPPING_LIST_SYNC_ENABLED", "false")
        buildConfigField("long", "SHOPPING_LIST_POLL_MS", "5000L")
        buildConfigField("String", "SHOPPING_LIST_SERVER_URL",
            javaStringLiteral(shoppingListServerUrl.getOrElse("")))
    }

    buildTypes {
        debug {
            val pollMs = shoppingListPollMs.getOrElse("5000").toLong()
            require(pollMs > 0) { "shoppingListPollMs must be positive" }
            buildConfigField("boolean", "SHOPPING_LIST_SYNC_ENABLED",
                shoppingListSyncEnabled.getOrElse("false").toBooleanStrict().toString())
            buildConfigField("long", "SHOPPING_LIST_POLL_MS", "${pollMs}L")
            buildConfigField("String", "SHOPPING_LIST_SERVER_URL",
                javaStringLiteral(shoppingListServerUrl.getOrElse("http://10.0.2.2:8000")))
        }
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.navigation.fragment)
    implementation(libs.navigation.ui)
    implementation(libs.okhttp)
    implementation(libs.gson)
    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}