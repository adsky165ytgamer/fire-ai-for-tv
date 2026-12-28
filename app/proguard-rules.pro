# --- Compile-time safety: zero reflection assumptions ---
# Strip debug/verbose/info logging in release APKs.
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}

# Do NOT add broad `-keep class com.fireai.** { *; }` or `-keep class Com.fire_AI.** { *; }` rules.
# Compose TV stability and runtime markers are shipped via consumer ProGuard rules.

# OkHttp optional TLS providers (absent on standard Android TV builds).
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Emit full mapping/usage/seeds audit artifacts for CI diffing & pre-ship review.
-printusage build/outputs/mapping/release/usage.txt
-printseeds build/outputs/mapping/release/seeds.txt
