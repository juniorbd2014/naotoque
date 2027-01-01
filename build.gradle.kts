plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
}

// O projeto fica no Google Drive; os arquivos de build vão para o disco local
// para não serem sincronizados nem travados pelo Drive.
val localBuildRoot: String? = System.getenv("LOCALAPPDATA")
if (localBuildRoot != null) {
    allprojects {
        layout.buildDirectory.set(File(localBuildRoot, "NaoToqueBuild/${project.name}"))
    }
}
