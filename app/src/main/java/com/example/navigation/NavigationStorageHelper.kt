package com.example.navigation

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Consent-gated persistent store for CELESTRA Eternal Route Memory (favorite places,
 * frequent places, trip history with deletion/clear) and active route pause/resume state.
 */
class NavigationStorageHelper(private val prefs: SharedPreferences) {

    fun isRememberPlacesConsentGranted(): Boolean =
        prefs.getBoolean(KEY_CONSENT_PLACES, false)

    fun setRememberPlacesConsent(granted: Boolean) {
        prefs.edit().putBoolean(KEY_CONSENT_PLACES, granted).apply()
    }

    fun isSaveTripHistoryConsentGranted(): Boolean =
        prefs.getBoolean(KEY_CONSENT_TRIPS, false)

    fun setSaveTripHistoryConsent(granted: Boolean) {
        prefs.edit().putBoolean(KEY_CONSENT_TRIPS, granted).apply()
    }

    fun isVoiceMuted(): Boolean =
        prefs.getBoolean(KEY_MUTE_NAV_VOICE, false)

    fun setVoiceMuted(muted: Boolean) {
        prefs.edit().putBoolean(KEY_MUTE_NAV_VOICE, muted).apply()
    }

    fun loadFavorites(): List<SavedNavPlace> {
        val raw = prefs.getString(KEY_FAVORITES_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                SavedNavPlace(
                    id = obj.optString("id"),
                    label = obj.optString("label"),
                    name = obj.optString("name"),
                    address = obj.optString("address"),
                    lat = obj.optDouble("lat"),
                    lng = obj.optDouble("lng"),
                    placeId = obj.optString("placeId").takeIf { it.isNotBlank() },
                    category = obj.optString("category", "favorite"),
                    visitCount = obj.optInt("visitCount", 1),
                    lastVisitedMs = obj.optLong("lastVisitedMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveFavorite(place: SavedNavPlace, bypassConsentCheck: Boolean = false): List<SavedNavPlace> {
        if (!bypassConsentCheck && !isRememberPlacesConsentGranted()) {
            return loadFavorites()
        }
        val current = loadFavorites().toMutableList()
        val idx = current.indexOfFirst {
            it.id == place.id || it.label.equals(place.label, ignoreCase = true)
        }
        if (idx >= 0) {
            val prev = current[idx]
            current[idx] = place.copy(visitCount = prev.visitCount + 1)
        } else {
            current.add(0, place)
        }
        val bounded = current.take(40)
        persistFavorites(bounded)
        return bounded
    }

    fun removeFavorite(placeId: String): List<SavedNavPlace> {
        val next = loadFavorites().filterNot { it.id == placeId }
        persistFavorites(next)
        return next
    }

    fun clearAllFavorites(): List<SavedNavPlace> {
        prefs.edit().remove(KEY_FAVORITES_JSON).apply()
        return emptyList()
    }

    private fun persistFavorites(items: List<SavedNavPlace>) {
        val arr = JSONArray()
        items.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("label", p.label)
                put("name", p.name)
                put("address", p.address)
                put("lat", p.lat)
                put("lng", p.lng)
                put("placeId", p.placeId ?: "")
                put("category", p.category)
                put("visitCount", p.visitCount)
                put("lastVisitedMs", p.lastVisitedMs)
            })
        }
        prefs.edit().putString(KEY_FAVORITES_JSON, arr.toString()).apply()
    }

    fun loadTripHistory(): List<TripHistoryEntry> {
        val raw = prefs.getString(KEY_TRIPS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val stopsArr = obj.optJSONArray("stopNames")
                val stops = if (stopsArr != null) {
                    (0 until stopsArr.length()).mapNotNull { s -> stopsArr.optString(s).takeIf { it.isNotBlank() } }
                } else {
                    emptyList()
                }
                TripHistoryEntry(
                    id = obj.optString("id"),
                    destinationName = obj.optString("destinationName"),
                    stopNames = stops,
                    startedAtMs = obj.optLong("startedAtMs"),
                    endedAtMs = obj.optLong("endedAtMs"),
                    totalDistanceMeters = obj.optDouble("totalDistanceMeters", 0.0),
                    routeSummary = obj.optString("routeSummary"),
                    completed = obj.optBoolean("completed", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun recordTrip(entry: TripHistoryEntry, bypassConsentCheck: Boolean = false): List<TripHistoryEntry> {
        if (!bypassConsentCheck && !isSaveTripHistoryConsentGranted()) {
            return loadTripHistory()
        }
        val next = (listOf(entry) + loadTripHistory().filterNot { it.id == entry.id }).take(50)
        persistTripHistory(next)
        return next
    }

    fun deleteTrip(tripId: String): List<TripHistoryEntry> {
        val next = loadTripHistory().filterNot { it.id == tripId }
        persistTripHistory(next)
        return next
    }

    fun clearTripHistory(): List<TripHistoryEntry> {
        prefs.edit().remove(KEY_TRIPS_JSON).apply()
        return emptyList()
    }

    private fun persistTripHistory(items: List<TripHistoryEntry>) {
        val arr = JSONArray()
        items.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("destinationName", t.destinationName)
                put("stopNames", JSONArray(t.stopNames))
                put("startedAtMs", t.startedAtMs)
                put("endedAtMs", t.endedAtMs)
                put("totalDistanceMeters", t.totalDistanceMeters)
                put("routeSummary", t.routeSummary)
                put("completed", t.completed)
            })
        }
        prefs.edit().putString(KEY_TRIPS_JSON, arr.toString()).apply()
    }

    fun saveActiveNavigationSnapshot(waypoints: List<NavWaypoint>, currentIndex: Int, phase: NavigationPhase) {
        if (waypoints.isEmpty() || phase == NavigationPhase.IDLE || phase == NavigationPhase.ARRIVED) {
            clearActiveNavigationSnapshot()
            return
        }
        val obj = JSONObject().apply {
            put("currentIndex", currentIndex)
            put("phase", phase.name)
            put("waypoints", JSONArray().apply {
                waypoints.forEach { wp ->
                    put(JSONObject().apply {
                        put("id", wp.id)
                        put("label", wp.label)
                        put("address", wp.address)
                        put("lat", wp.lat)
                        put("lng", wp.lng)
                        put("placeId", wp.placeId ?: "")
                        put("isCompleted", wp.isCompleted)
                        put("verifiedFromPlaces", wp.verifiedFromPlaces)
                    })
                }
            })
        }
        prefs.edit().putString(KEY_ACTIVE_NAV_SNAPSHOT, obj.toString()).apply()
    }

    fun restoreActiveNavigationSnapshot(): Triple<List<NavWaypoint>, Int, NavigationPhase>? {
        val raw = prefs.getString(KEY_ACTIVE_NAV_SNAPSHOT, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val wpArr = obj.optJSONArray("waypoints") ?: return null
            val list = (0 until wpArr.length()).mapNotNull { i ->
                val w = wpArr.optJSONObject(i) ?: return@mapNotNull null
                NavWaypoint(
                    id = w.optString("id"),
                    label = w.optString("label"),
                    address = w.optString("address"),
                    lat = w.optDouble("lat"),
                    lng = w.optDouble("lng"),
                    placeId = w.optString("placeId").takeIf { it.isNotBlank() },
                    isCompleted = w.optBoolean("isCompleted", false),
                    verifiedFromPlaces = w.optBoolean("verifiedFromPlaces", false)
                )
            }
            if (list.isEmpty()) return null
            val idx = obj.optInt("currentIndex", 0).coerceIn(0, list.lastIndex)
            val phase = runCatching {
                NavigationPhase.valueOf(obj.optString("phase", NavigationPhase.PAUSED.name))
            }.getOrDefault(NavigationPhase.PAUSED)
            Triple(list, idx, phase)
        }.getOrNull()
    }

    fun clearActiveNavigationSnapshot() {
        prefs.edit().remove(KEY_ACTIVE_NAV_SNAPSHOT).apply()
    }

    companion object {
        private const val KEY_CONSENT_PLACES = "nav_consent_remember_places"
        private const val KEY_CONSENT_TRIPS = "nav_consent_save_trip_history"
        private const val KEY_MUTE_NAV_VOICE = "nav_mute_voice_announcements"
        private const val KEY_FAVORITES_JSON = "nav_favorites_json"
        private const val KEY_TRIPS_JSON = "nav_trip_history_json"
        private const val KEY_ACTIVE_NAV_SNAPSHOT = "nav_active_snapshot_json"
    }
}
