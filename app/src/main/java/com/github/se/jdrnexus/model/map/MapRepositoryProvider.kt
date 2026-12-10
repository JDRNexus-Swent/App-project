// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.map

import android.content.Context
import android.location.Geocoder
import android.location.LocationManager
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore

/**
 * Provides the map repositories used by the app. [mapRepository] is mutable for testing purposes.
 */
object MapRepositoryProvider {
  private val _mapRepository: MapRepository by lazy { MapRepositoryFirestore(Firebase.firestore) }

  /** Campaign sessions shown on the map, read from Firestore. */
  var mapRepository: MapRepository = _mapRepository

  /**
   * When set, [locationRepository] returns it instead of the platform services. For tests that run
   * the whole app and cannot depend on the platform geocoder, an online service; null by default.
   */
  @VisibleForTesting var locationRepositoryOverride: MapLocationRepository? = null

  /**
   * City search and device location backed by the platform services of [context], or
   * [locationRepositoryOverride] when it is set.
   *
   * Unlike [mapRepository], this one needs a [Context], so it is built on request instead of being
   * stored. The application context is used so that the repository never holds an Activity.
   */
  fun locationRepository(context: Context): MapLocationRepository {
    locationRepositoryOverride?.let {
      return it
    }
    val appContext = context.applicationContext
    return MapLocationRepositoryAndroid(
        geocoder = Geocoder(appContext),
        locationManager = checkNotNull(appContext.getSystemService(LocationManager::class.java)),
        callbackExecutor = ContextCompat.getMainExecutor(appContext),
    )
  }
}
