# MapLibre Native & GeoJSON (JNI + Gson reflection safety for release builds)
-keep class org.maplibre.android.** { *; }
-keep class org.maplibre.geojson.** { *; }
-dontwarn org.maplibre.**

# AndroidX Car App Library protocol models
-keep class androidx.car.app.** { *; }
