# R8 rules for MixFlix release builds.
# Libraries that ship their own rules (Retrofit, OkHttp, Media3, Room, Coil, DataStore,
# Compose) need nothing here. These rules cover what this app reads by reflection.

# Keep generic type information: Retrofit return types and Gson TypeToken need it.
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*

# --- Gson models -------------------------------------------------------------
# Gson fills these classes by field name, so their fields and constructors must keep
# their names. TMDB and subtitle responses:
-keep class com.pokerlanka.mixflix.core.network.Tmdb*Dto { *; }
-keep class com.pokerlanka.mixflix.core.network.TmdbListResponse { *; }
-keep class com.pokerlanka.mixflix.core.network.StremioSub* { *; }
-keep class com.pokerlanka.mixflix.core.network.OpenSubRestDto { *; }
# servers.json and the per-server statistics file:
-keep class com.pokerlanka.mixflix.core.servers.ServerList$ListDto { *; }
-keep class com.pokerlanka.mixflix.core.servers.ServerList$ServerDto { *; }
-keep class com.pokerlanka.mixflix.core.servers.ServerStats { *; }
# Subtitles saved with a download (JSON in the downloads table):
-keep class com.pokerlanka.mixflix.core.download.SavedSubtitle { *; }
# Phone <-> TV remote messages:
-keep class com.pokerlanka.mixflix.core.remote.RemoteCommand { *; }
-keep class com.pokerlanka.mixflix.core.remote.RemoteResponse { *; }
-keep class com.pokerlanka.mixflix.core.remote.RemoteSubtitle { *; }
# Anonymous TypeToken subclasses (object : TypeToken<List<...>>() {}):
-keep,allowobfuscation,allowshrinking class com.google.gson.reflect.TypeToken
-keep,allowobfuscation,allowshrinking class * extends com.google.gson.reflect.TypeToken

# --- WebView bridge ------------------------------------------------------------
# The stream-finding page script calls these methods by name.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# --- Ktor (TV remote server) ---------------------------------------------------
# Ktor refers to desktop-Java debugging and logging classes that Android doesn't have.
# They are only used on code paths Android never runs.
-dontwarn java.lang.management.ManagementFactory
-dontwarn java.lang.management.RuntimeMXBean
-dontwarn org.slf4j.impl.StaticLoggerBinder

# --- Credential Manager (Google sign-in) -------------------------------------
# Credential Manager finds its Play services provider by reflection.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** {
  *;
}
