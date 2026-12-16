# StatusBarManager.expandNotificationsPanel is called by reflection.
-keepclassmembers class android.app.StatusBarManager { *; }

# Hidden framework classes reached by reflection through Shizuku.
-dontwarn android.app.IActivityTaskManager**
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
