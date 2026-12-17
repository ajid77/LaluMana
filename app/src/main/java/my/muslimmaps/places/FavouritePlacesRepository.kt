package my.muslimmaps.places

import android.content.Context
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.NavigationDestination
import my.muslimmaps.navigation.RoutePoint
import org.json.JSONArray
import org.json.JSONObject

object FavouritePlacesRepository {
    private const val PREFS_NAME = "lalumana_favourites"
    private const val KEY_FAVOURITES = "favourites_json"

    fun readAll(context: Context): List<NavigationDestination> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FAVOURITES, "[]")
            .orEmpty()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        NavigationDestination(
                            name = o.optString("name", "Lokasi"),
                            latitude = o.optDouble("lat", 0.0),
                            longitude = o.optDouble("lon", 0.0),
                            subtitle = o.optString("subtitle", ""),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun incrementVisitIfSaved(context: Context, lat: Double, lon: Double) {
        // Hook untuk kemaskini kekerapan lawatan lokasi tersimpan
    }

    fun isRoutineOrFavouriteDestination(context: Context, lat: Double, lon: Double): Boolean {
        val pt = RoutePoint(lat, lon)
        return readAll(context).any { GeoMath.distanceMeters(RoutePoint(it.latitude, it.longitude), pt) <= 500.0 }
    }
}
