package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

sealed interface GpsFetchResult {
  data class Success(val latitude: Double, val longitude: Double) : GpsFetchResult
  data object PermissionDenied : GpsFetchResult
  data object GpsDisabled : GpsFetchResult
  data object Unavailable : GpsFetchResult
}

object LocationHelper {

  fun hasLocationPermission(context: Context): Boolean {
    val coarse = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val fine = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    return coarse || fine
  }

  fun isLocationEnabled(context: Context): Boolean {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
    return LocationManagerCompat.isLocationEnabled(manager)
  }

  @SuppressLint("MissingPermission")
  suspend fun fetchCurrentOrLastKnown(context: Context): GpsFetchResult {
    if (!hasLocationPermission(context)) {
      return GpsFetchResult.PermissionDenied
    }

    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
      ?: return GpsFetchResult.Unavailable

    if (!LocationManagerCompat.isLocationEnabled(manager)) {
      return GpsFetchResult.GpsDisabled
    }

    // Check fresh fix first using coarse-friendly Network/Fused provider, then GPS
    val providersToTry = buildList {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        safeIsProviderEnabled(manager, LocationManager.FUSED_PROVIDER)
      ) {
        add(LocationManager.FUSED_PROVIDER)
      }
      if (safeIsProviderEnabled(manager, LocationManager.NETWORK_PROVIDER)) {
        add(LocationManager.NETWORK_PROVIDER)
      }
      if (safeIsProviderEnabled(manager, LocationManager.GPS_PROVIDER)) {
        add(LocationManager.GPS_PROVIDER)
      }
    }

    val freshLocation = withTimeoutOrNull(7_500L) {
      for (provider in providersToTry) {
        val loc = withTimeoutOrNull(2_800L) {
          requestSingleLocation(context, manager, provider)
        }
        if (loc != null && isValidCoord(loc)) {
          return@withTimeoutOrNull loc
        }
      }
      null
    }

    if (freshLocation != null && isValidCoord(freshLocation)) {
      return GpsFetchResult.Success(freshLocation.latitude, freshLocation.longitude)
    }

    // Fallback to freshest system cached location
    val lastKnown = withContext(Dispatchers.IO) {
      bestLastKnownLocation(manager)
    }
    return if (lastKnown != null && isValidCoord(lastKnown)) {
      GpsFetchResult.Success(lastKnown.latitude, lastKnown.longitude)
    } else {
      GpsFetchResult.Unavailable
    }
  }

  @SuppressLint("MissingPermission")
  private suspend fun requestSingleLocation(
    context: Context,
    manager: LocationManager,
    provider: String,
  ): Location? = suspendCancellableCoroutine { cont ->
    val signal = CancellationSignal()
    cont.invokeOnCancellation { signal.cancel() }
    try {
      LocationManagerCompat.getCurrentLocation(
        manager,
        provider,
        signal,
        ContextCompat.getMainExecutor(context),
      ) { location ->
        if (cont.isActive) {
          cont.resume(location)
        }
      }
    } catch (_: SecurityException) {
      if (cont.isActive) cont.resume(null)
    } catch (_: Exception) {
      if (cont.isActive) cont.resume(null)
    }
  }

  @SuppressLint("MissingPermission")
  private fun bestLastKnownLocation(manager: LocationManager): Location? {
    val candidates = mutableListOf<Location>()
    val providers = buildList {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        add(LocationManager.FUSED_PROVIDER)
      }
      add(LocationManager.NETWORK_PROVIDER)
      add(LocationManager.GPS_PROVIDER)
      add(LocationManager.PASSIVE_PROVIDER)
    }
    for (p in providers) {
      try {
        manager.getLastKnownLocation(p)?.let { candidates.add(it) }
      } catch (_: Exception) {
        // Ignore unavailable provider
      }
    }
    return candidates
      .filter { isValidCoord(it) }
      .maxByOrNull { it.time }
  }

  private fun safeIsProviderEnabled(manager: LocationManager, provider: String): Boolean {
    return try {
      manager.isProviderEnabled(provider)
    } catch (_: IllegalArgumentException) {
      false
    } catch (_: SecurityException) {
      false
    }
  }

  private fun isValidCoord(location: Location): Boolean {
    return !location.latitude.isNaN() &&
      !location.longitude.isNaN() &&
      location.latitude in -90.0..90.0 &&
      location.longitude in -180.0..180.0 &&
      (location.latitude != 0.0 || location.longitude != 0.0)
  }
}
