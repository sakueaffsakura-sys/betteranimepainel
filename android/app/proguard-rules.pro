# R8 ligado na versão final: Compose fica mais rápido e o APK menor.
# Unity Ads (SDK usa reflexão e WebView com JavaScript)
-keep class com.unity3d.** { *; }
-dontwarn com.unity3d.**
# Ponte JavaScript de WebViews, caso exista
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
# Media3/ExoPlayer: extensões carregadas por nome
-keep class androidx.media3.decoder.** { *; }
-dontwarn androidx.media3.**
# Mantém nomes nos relatórios de erro (linha/arquivo)
-keepattributes SourceFile,LineNumberTable
