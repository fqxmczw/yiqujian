# Keep serialization classes and Android entry points
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keep class com.express.pickup.core.** { *; }
-keep class com.express.pickup.PickupNotificationService { *; }
