# Keep SSH library & crypto provider classes that rely on reflection.
-keep class net.schmizz.** { *; }
-keep class com.hierynomus.** { *; }
-keep class org.bouncycastle.** { *; }
-keep class net.i2p.crypto.** { *; }
-keep class org.slf4j.** { *; }

# Keep enum valueOf/values for persisted HostProfile JSON parsing.
-keepclassmembers enum com.fanzhh.screenport.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

-keepattributes Signature,InnerClasses,EnclosingMethod,LineNumberTable

-dontwarn net.schmizz.**
-dontwarn com.hierynomus.**
-dontwarn org.bouncycastle.**
-dontwarn net.i2p.crypto.**
-dontwarn javax.annotation.**
-dontwarn javax.naming.**
-dontwarn javax.management.**
-dontwarn org.slf4j.**
-dontwarn java.lang.invoke.**
