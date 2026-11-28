# CarToon release rules. Keep only what reflection or SDKs need.
-keep class com.spotify.** { *; }
-dontwarn com.spotify.**
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**
-keepattributes *Annotation*,Signature,InnerClasses
# Bluetooth callbacks are called by the system
-keep class * extends android.bluetooth.BluetoothGattCallback { *; }
-keep class * extends android.content.BroadcastReceiver
-keep class * extends android.app.Service
# Dictionary and descriptions are read from assets as JSON
-keepclassmembers class org.json.** { *; }
