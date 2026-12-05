import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Credenciais da keystore de release (ver RELEASING.md).
// O bloco plugins tem de ser a primeira coisa do script, por isso estas linhas
// vem logo a seguir a ele.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        FileInputStream(keystorePropertiesFile).use { load(it) }
    }
}

android {
    namespace = "pt.haconnect.predit"
    compileSdk = 36

    defaultConfig {
        applicationId = "pt.haconnect.predit"
        minSdk = 26
        targetSdk = 36
        versionCode = 36
        versionName = "2.6.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    flavorDimensions += "canal"
    productFlavors {
        create("github") {
            dimension = "canal"
            buildConfigField("boolean", "OTA_ATIVO", "true")
        }
        create("playstore") {
            dimension = "canal"
            buildConfigField("boolean", "OTA_ATIVO", "false")
        }
    }

    signingConfigs {
        create("release") {
            if (keystorePropertiesFile.exists()) {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile", ""))
                storePassword = keystoreProperties.getProperty("storePassword", "")
                keyAlias = keystoreProperties.getProperty("keyAlias", "")
                keyPassword = keystoreProperties.getProperty("keyPassword", "")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = if (keystorePropertiesFile.exists()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        // A versao instalada vem do BuildConfig (Mais -> Atualizações, Fase 11d.2).
        buildConfig = true
    }
    sourceSets {
        // Assets do androidTest, em dois sítios:
        //  - schemas/: os JSON do Room, para os testes de migração;
        //  - src/androidTest/assets/: os PDFs de origem dos recibos, que só existem na
        //    máquina de quem corre o teste de extração de fixtures (pasta no .gitignore).
        getByName("androidTest").assets.srcDirs(
            files("$projectDir/schemas"),
            files("$projectDir/src/androidTest/assets")
        )
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    androidTestImplementation(libs.androidx.room.testing)
    implementation(libs.androidx.navigation.compose)
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    // A pagina do portal ICTS guardada pelo Chrome (.mht/.mhtml) e HTML: le-se com Jsoup, sem OCR
    // nem login no portal. Ver domain/importacao/LeitorMhtml e LeitorPortalIcts.
    implementation(libs.jsoup)
    // Os codigos do portal que o utilizador ja associou (codigo -> tipo) ficam em DataStore.
    implementation(libs.androidx.datastore.preferences)
    // Avisos de turno: vespera as 20:00 e 1 hora antes (ver ui/notificacoes).
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit)
    // org.json a serio nos testes JVM: o android.jar de teste so tem stubs ("Method not
    // mocked") e a leitura do version.json e feita com org.json.
    testImplementation("org.json:json:20240303")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
