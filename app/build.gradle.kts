import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Chave de envio para a Play Store. Fica fora da pasta do projeto (e do Google Drive), em
// <pasta do usuário>\.naotoque\keystore.properties. Sem ela, o build de release sai sem assinatura.
val keystoreProps = Properties().apply {
    val arquivo = File(System.getProperty("user.home"), ".naotoque/keystore.properties")
    if (arquivo.exists()) arquivo.inputStream().use { load(it) }
}

android {
    namespace = "br.com.naotoque"
    compileSdk = 36
    buildToolsVersion = "35.0.1"

    defaultConfig {
        applicationId = "br.com.naotoque"
        minSdk = 24 // Android 7.0: a versão mais antiga com o atalho das Configurações rápidas
        targetSdk = 36
        versionCode = 7
        versionName = "1.6"
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Testes da regra dos links permitidos (Links.kt), rodados no computador.
    testImplementation("junit:junit:4.13.2")
}

val raiz = rootProject.layout.projectDirectory

// Depois de compilar, deixa na raiz o instalador para compartilhar (NaoToque.apk, assinado com a
// chave de release) e a versão dele para o "Instalar NaoToque.bat".
val publicarInstalador = tasks.register("publicarInstalador") {
    val saida = layout.buildDirectory.dir("outputs/apk/release")
    doLast {
        copy {
            from(saida.map { it.file("app-release.apk") })
            into(raiz)
            rename { "NaoToque.apk" }
        }
        copy {
            from(saida.map { it.file("output-metadata.json") })
            into(raiz.dir("instalador"))
            rename { "versao.json" }
        }
    }
}
tasks.matching { it.name == "assembleRelease" }.configureEach { finalizedBy(publicarInstalador) }

// Depois de gerar o pacote da Play Store, copia para a pasta "loja".
val publicarLoja = tasks.register("publicarLoja") {
    val saida = layout.buildDirectory.dir("outputs/bundle/release")
    doLast {
        copy {
            from(saida.map { it.file("app-release.aab") })
            into(raiz.dir("loja"))
            rename { "NaoToque.aab" }
        }
    }
}
tasks.matching { it.name == "bundleRelease" }.configureEach { finalizedBy(publicarLoja) }
