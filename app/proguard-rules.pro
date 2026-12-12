# Tink (used by androidx.security-crypto) refers to annotation classes that aren't shipped.
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn com.google.api.client.http.**
-dontwarn org.joda.time.**
-keep class com.google.crypto.tink.** { *; }

# org.json is part of Android; nothing in the app is used through reflection.
