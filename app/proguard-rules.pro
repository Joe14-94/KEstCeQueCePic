# Règles R8 conservatrices (v0.5.0).
#
# Contexte : la v0.3.2 minifiée plantait au lancement avec
# "Field value_ for b2.i not found" — une bibliothèque lisait un champ
# par réflexion et R8 l'avait renommé/supprimé. Règles larges mais sûres
# pour les couches à risque (coroutines, Compose, DataStore, CameraX),
# + attributs nécessaires (annotations Compose, signatures Kotlin).

-keep class kotlinx.coroutines.** { *; }
-keep class kotlin.Metadata { *; }
-keep class kotlin.jvm.internal.** { *; }
-keep class kotlin.text.** { *; }
-dontwarn kotlin.**
-keep class androidx.compose.** { *; }
-keep class androidx.datastore.** { *; }
-keep class androidx.camera.** { *; }
-keep class androidx.lifecycle.** { *; }

-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature, SourceFile, LineNumberTable

# Composable : les méthodes annotées doivent garder leur descripteur
-keepclassmembers class * {
    @androidx.compose.runtime.Composable <methods>;
}

# DataStore : les préférences sont référencees par clé typée
-keep class androidx.datastore.preferences.** { *; }

# Ne pas avertir sur les classes optionnelles absentes
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
