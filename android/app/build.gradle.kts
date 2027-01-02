plugins {
    id("com.android.application")
    // Compilador do Compose do Kotlin 2.x (recompõe bem menos: "strong skipping" ligado).
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.betteranime.app"
    compileSdk = 37
    // NDK só para extrair os símbolos de depuração do código nativo (Unity Ads e Compose) para o Google Play.
    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = "com.betteranime.ofc.com"
        // Android 7.0+: entra também nas TV Box mais simples (muitas ainda são Android 7).
        minSdk = 24
        targetSdk = 37
        versionCode = (project.findProperty("versionCode") as String?)?.toInt() ?: 87
        versionName = "${versionCode}.0"
    }

    signingConfigs {
        create("release") {
            val ks = System.getenv("BA_KEYSTORE")
            if (ks != null) {
                storeFile = file(ks)
                storePassword = System.getenv("BA_KEYSTORE_PASS")
                keyAlias = "betteranime"
                keyPassword = System.getenv("BA_KEYSTORE_PASS")
            }
        }
    }
    buildTypes {
        // Versão de teste (Run no Android Studio): app separado "BA Teste", instala ao lado do app do Play.
        debug {
            applicationIdSuffix = ".teste"
            versionNameSuffix = "-teste"
            manifestPlaceholders["appLabel"] = "BA Teste"
        }
        release {
            manifestPlaceholders["appLabel"] = "Better Anime"
            if (System.getenv("BA_KEYSTORE") != null) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            // Envia junto do AAB os símbolos do código nativo (tira o aviso do Play e melhora os relatórios de falha/ANR).
            ndk { debugSymbolLevel = "SYMBOL_TABLE" }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // java.time (datas) também no Android 7.
        isCoreLibraryDesugaringEnabled = true
    }
    lint {
        textReport = true
        abortOnError = false
        checkDependencies = false
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // Versões estáveis mais novas (dezembro de 2026).
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    val composeBom = platform("androidx.compose:compose-bom:2026.08.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation-core")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")

    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.11.1")
    implementation("androidx.media3:media3-database:1.11.1")

    implementation("com.unity3d.ads:unity-ads:4.22.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    // Páginas do site dentro do app (salas e amigos): script e mensagens só para o próprio site.
    implementation("androidx.webkit:webkit:1.18.0")
    // Atualizações dentro do app pelo Google Play (obrigatória = imediata, opcional = flexível).
    implementation("com.google.android.play:app-update-ktx:2.1.0")
    implementation("com.google.android.play:review:2.0.2")
    // QR Code do login da TV (só o gerador, sem câmera).
    implementation("com.google.zxing:core:3.5.3")
    // Leitor de QR do Google (no celular: ler o QR da TV). Não precisa da permissão de câmera.
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    // Aplica os perfis de otimização das bibliotecas (Compose, Media3) também fora do Play: abre e rola mais liso.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
}

// As bibliotecas nativas (Unity Ads e Compose) já vêm sem tabela de símbolos completa, então o
// SYMBOL_TABLE acima não gera nada. Envia no AAB a própria .so de cada ABI como arquivo de símbolos
// (tem os símbolos dinâmicos): o Play deixa de avisar e usa o que existe para ler as falhas nativas.
tasks.matching { it.name == "extractReleaseNativeSymbolTables" }.configureEach {
    doLast {
        val abis = setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
        val outDir = outputs.files.files.firstOrNull { !it.name.contains('.') } ?: return@doLast
        inputs.files.files.filter { it.isFile && it.name.endsWith(".so") && it.parentFile.name in abis }.forEach { so ->
            val dest = File(outDir, "${so.parentFile.name}/${so.name}.sym")
            if (!dest.exists()) { dest.parentFile.mkdirs(); so.copyTo(dest) }
        }
        println("Símbolos nativos: " + outDir.walk().filter { it.isFile }.count() + " arquivo(s) em $outDir")
    }
}
