# R8 rules for the Nimbus sample.
#
# Deliberately short. Compose, kotlinx.serialization and multiplatform-settings all ship consumer
# rules inside their artifacts, so the only entries here are the ones this app needs itself. A rule
# that is not justified below does not belong in this file: every keep is code R8 may not shrink.

# kotlinx.serialization generates a $$serializer for each @Serializable class and reaches it through
# the companion. The serialization artifact keeps its own runtime, but the generated serializers in
# OUR classes still need to survive, or settings fail to load at runtime.
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <1>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

# The GL fallback (Android below API 33) reaches EGL/GLES through the platform classes only, and
# FileProvider is resolved from the manifest, so R8 keeps both without help. Nothing to add.

# Keeping line numbers makes a release stack trace readable; the source file name itself is renamed
# so it gives nothing away.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
