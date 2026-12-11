# Gson reflection-based models used by GitHub/Drive/AI clients
-keep class com.smfta.appsbuild.data.remote.** { *; }
-keep class com.smfta.appsbuild.data.github.** { *; }
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
# Retrofit interfaces and their generic signatures
-keepattributes Signature,InnerClasses,EnclosingMethod,AnnotationDefault,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-keep,allowobfuscation interface retrofit2.Response
-keep,includedescriptorclasses class com.smfta.appsbuild.data.github.**$$*Retrofit2Service* { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn com.google.gson.**
