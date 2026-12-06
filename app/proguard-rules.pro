# Keep SSH library pieces that rely on reflection / providers.
-keep class net.schmizz.** { *; }
-keep class org.bouncycastle.** { *; }
-keep class net.i2p.crypto.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn net.i2p.crypto.**
-dontwarn javax.annotation.**
-dontwarn org.slf4j.**
