# Gson reads and writes these by reflection (saved data and the remote coach.json).
-keep class app.vigor.data.** { *; }
-keep class app.vigor.science.CoachParams { *; }
-keep class app.vigor.science.RemoteTip { *; }
-keepattributes Signature,*Annotation*
# Optional dependencies referenced by the SDK / OkHttp that Android does not ship.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn kotlinx.coroutines.debug.**
-dontwarn java.lang.management.**
-dontwarn org.slf4j.**
