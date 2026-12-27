# Everything of our own: the preference tree, the services and the receivers are all reached by
# name from XML or from the system, so none of it may be renamed or dropped.
-keep class de.atc1441.oepllink.** { *; }
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Room builds the database class at compile time and then asks for it by name at runtime. The
# shrinker cannot see that call, removes the constructor, and the app dies on its first start
# inside the library's own initialiser - which is what WorkManager does the moment the process
# comes up.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keepclassmembers class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.room.RoomDatabase { *; }

# The same shape of problem one layer up: an initialiser named in the manifest's startup
# provider, and a worker the scheduler instantiates by class name.
-keep class * implements androidx.startup.Initializer { <init>(); }
-keep class * extends androidx.work.ListenableWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Preferences are inflated from XML, so a custom one is only ever named as a string.
-keep class * extends androidx.preference.Preference { <init>(...); }

# Material and AppCompat views are likewise inflated by name from the layouts.
-keep class * extends android.view.View { <init>(android.content.Context, android.util.AttributeSet); }
