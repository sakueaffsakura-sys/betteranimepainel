// AGP 9 já traz o Kotlin embutido (não se aplica mais o plugin kotlin-android).
// O Kotlin usado é o desta linha do classpath (versão estável mais nova).
buildscript {
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
    }
}
plugins {
    id("com.android.application") version "9.3.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
