package com.safewalk.app.fragments

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.safewalk.app.R
import com.safewalk.app.databinding.FragmentActiveWalkBinding
import com.safewalk.app.models.Journey
import com.safewalk.app.services.DetectionStatus
import com.safewalk.app.services.MovementAlertCenter
import com.safewalk.app.services.TrackingService
import com.safewalk.app.services.TrackingSnapshot
import com.safewalk.app.services.TrackingStore
import com.safewalk.app.utils.DistanceFormat
import com.safewalk.app.utils.TimeFormat
import com.safewalk.app.utils.WalkEvent
import com.safewalk.app.viewmodels.ActiveJourneyState
import com.safewalk.app.viewmodels.ActiveJourneyViewModel
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import kotlin.math.roundToInt

class ActiveWalkFragment : BaseFragment<FragmentActiveWalkBinding>(FragmentActiveWalkBinding::inflate) {

    private enum class LocationAction { NONE, ALLOW_PERMISSION, OPEN_LOCATION_SETTINGS }

    private val viewModel: ActiveJourneyViewModel by viewModels()

    private val handler = Handler(Looper.getMainLooper())
    private var journey: Journey? = null
    private var snapshot = TrackingSnapshot()

    private var routeLine: Polyline? = null
    private var startMarker: Marker? = null
    private var meMarker: Marker? = null
    private var cameraCentered = false
    private var following = true

    private var locationReady = false
    private var locationAction = LocationAction.NONE
    private var askedForLocation = false
    private var rationaleShown = false

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        askedForLocation = true
        refreshLocationState()
    }

    // Tracking works with or without it; without it the tracking notification may stay hidden
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    // Refreshes the elapsed time every second while the screen is visible
    private val ticker = object : Runnable {
        override fun run() {
            updateElapsed()
            handler.postDelayed(this, 1000L)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val navController = findNavController()
        following = true
        cameraCentered = false
        routeLine = null
        startMarker = null
        meMarker = null

        setUpMap()

        // SOS must always be available, even while the journey is still loading
        binding.btnSos.setOnClickListener { navController.navigate(R.id.action_activeWalk_to_sos) }
        binding.btnEndJourney.setOnClickListener { confirmEnd() }
        binding.btnRecenter.setOnClickListener {
            following = true
            binding.btnRecenter.isVisible = false
            updateMap()
        }
        binding.btnLocationAction.setOnClickListener {
            when (locationAction) {
                LocationAction.ALLOW_PERMISSION -> onAllowLocationClicked()
                LocationAction.OPEN_LOCATION_SETTINGS ->
                    startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                LocationAction.NONE -> Unit
            }
        }

        viewModel.state.observe(viewLifecycleOwner) { state ->
            when (state) {
                is ActiveJourneyState.Loading -> {
                    if (journey == null) binding.tvDestination.setText(R.string.contact_loading)
                }
                is ActiveJourneyState.Active -> {
                    journey = state.journey
                    binding.tvDestination.text = state.journey.destination
                    binding.tvExpected.text =
                        getString(R.string.duration_minutes_format, state.journey.expectedDurationMin)
                    updateElapsed()
                    renderTracking()
                    maybePromptForLocation()
                    refreshLocationState()
                }
                is ActiveJourneyState.None -> {
                    Toast.makeText(requireContext(), R.string.msg_no_active_journey, Toast.LENGTH_LONG).show()
                    navController.navigate(R.id.action_activeWalk_to_home)
                }
                is ActiveJourneyState.Failed -> {
                    Snackbar.make(binding.root, R.string.error_walk_load, Snackbar.LENGTH_LONG)
                        .setAction(R.string.btn_retry) { viewModel.load() }
                        .show()
                }
            }
            updateButtons()
        }

        viewModel.isEnding.observe(viewLifecycleOwner) { updateButtons() }

        viewModel.events.observe(viewLifecycleOwner) { event ->
            when (val result = event.getContentIfNotHandled()) {
                is WalkEvent.Ended -> {
                    TrackingService.stop(requireContext())
                    Toast.makeText(requireContext(), R.string.msg_journey_completed, Toast.LENGTH_SHORT).show()
                    navController.navigate(R.id.action_activeWalk_to_home)
                }
                is WalkEvent.Error -> Snackbar.make(binding.root, result.messageRes, Snackbar.LENGTH_LONG).show()
                else -> Unit
            }
        }

        TrackingStore.snapshot.observe(viewLifecycleOwner) { snap ->
            snapshot = snap
            renderTracking()
        }

        MovementAlertCenter.detectionStatus.observe(viewLifecycleOwner) { status ->
            binding.tvDetectionStatus.setText(
                when (status) {
                    DetectionStatus.ACTIVE -> R.string.detection_on
                    DetectionStatus.NO_SENSOR -> R.string.detection_no_sensor
                    DetectionStatus.OFF -> R.string.detection_off
                }
            )
        }

        viewModel.load()
    }

    // ---------- Map (osmdroid / OpenStreetMap) ----------

    @SuppressLint("ClickableViewAccessibility")
    private fun setUpMap() {
        val map = binding.mapView
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        map.zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        map.controller.setZoom(17.0)
        // Until the first GPS fix, show a neutral view (Tunisia)
        map.controller.setCenter(GeoPoint(34.0, 9.0))
        map.controller.setZoom(6.0)

        // As soon as the user drags the map, stop auto-following and offer a Recenter button
        map.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_MOVE && following) {
                following = false
                binding.btnRecenter.isVisible = true
            }
            false
        }
    }

    override fun onStart() {
        super.onStart()
        handler.post(ticker)
    }

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
        refreshLocationState()
    }

    override fun onPause() {
        binding.mapView.onPause()
        super.onPause()
    }

    override fun onStop() {
        handler.removeCallbacks(ticker)
        super.onStop()
    }

    override fun onDestroyView() {
        handler.removeCallbacks(ticker)
        binding.mapView.onDetach()
        routeLine = null
        startMarker = null
        meMarker = null
        super.onDestroyView()
    }

    // ---------- Location permission and state ----------

    private fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun isLocationEnabled(): Boolean {
        val manager = requireContext().getSystemService(LocationManager::class.java) ?: return false
        return LocationManagerCompat.isLocationEnabled(manager)
    }

    private fun maybePromptForLocation() {
        if (journey == null || hasFineLocationPermission() || askedForLocation || rationaleShown) return
        rationaleShown = true
        showRationaleThenRequest()
    }

    private fun showRationaleThenRequest() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.location_rationale_title)
            .setMessage(R.string.location_rationale_message)
            .setNegativeButton(R.string.btn_not_now, null)
            .setPositiveButton(R.string.btn_continue) { _, _ -> requestLocationPermissions() }
            .show()
    }

    private fun requestLocationPermissions() {
        locationPermissionLauncher.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }

    private fun onAllowLocationClicked() {
        when {
            !askedForLocation -> showRationaleThenRequest()
            shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION) ->
                requestLocationPermissions()
            else -> startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", requireContext().packageName, null)
                )
            )
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || notificationsAsked) return
        val granted = ContextCompat.checkSelfPermission(
            requireContext(), Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return
        notificationsAsked = true
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** Decides what to show (problem + button, or live GPS status) and starts tracking when everything is OK. */
    private fun refreshLocationState() {
        if (view == null) return
        when {
            !hasFineLocationPermission() -> {
                val permanentlyDenied = askedForLocation &&
                    !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
                showLocationProblem(
                    R.string.gps_permission_needed,
                    if (permanentlyDenied) R.string.btn_open_settings else R.string.btn_allow_location,
                    LocationAction.ALLOW_PERMISSION
                )
            }
            !isLocationEnabled() -> showLocationProblem(
                R.string.gps_turned_off,
                R.string.btn_open_settings,
                LocationAction.OPEN_LOCATION_SETTINGS
            )
            else -> {
                locationReady = true
                locationAction = LocationAction.NONE
                binding.btnLocationAction.isVisible = false
                journey?.let { TrackingService.start(requireContext(), it) }
                requestNotificationPermissionIfNeeded()
                renderGpsStatus()
            }
        }
    }

    private fun showLocationProblem(@StringRes message: Int, @StringRes buttonLabel: Int, action: LocationAction) {
        locationReady = false
        locationAction = action
        binding.tvGpsStatus.setText(message)
        binding.tvGpsStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.safewalk_red))
        binding.btnLocationAction.setText(buttonLabel)
        binding.btnLocationAction.isVisible = true
    }

    // ---------- Rendering ----------

    private fun renderTracking() {
        if (view == null) return
        val current = journey ?: return
        val live = snapshot.journeyId == current.id
        val distance = if (live) snapshot.distanceMeters else current.distanceMeters
        binding.tvDistance.text = DistanceFormat.format(distance)
        renderGpsStatus()
        if (live) updateMap()
    }

    private fun renderGpsStatus() {
        if (!locationReady) return
        val current = journey
        val live = current != null && snapshot.journeyId == current.id
        val accuracy = snapshot.accuracyMeters

        val text = if (!live || accuracy == null) {
            getString(R.string.gps_searching)
        } else if (!snapshot.gpsAvailable) {
            getString(R.string.gps_lost)
        } else {
            val meters = accuracy.roundToInt()
            when {
                accuracy <= 20f -> getString(R.string.gps_good, meters)
                accuracy <= 50f -> getString(R.string.gps_fair, meters)
                else -> getString(R.string.gps_weak, meters)
            }
        }
        val good = live && accuracy != null && snapshot.gpsAvailable && accuracy <= 20f
        binding.tvGpsStatus.text = text
        binding.tvGpsStatus.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (good) R.color.safewalk_teal_dark else R.color.safewalk_text_secondary
            )
        )
    }

    private fun updateMap() {
        val map = binding.mapView
        val points = snapshot.path

        // Route line
        val line = routeLine ?: Polyline().apply {
            outlinePaint.color = ContextCompat.getColor(requireContext(), R.color.safewalk_teal)
            outlinePaint.strokeWidth = 10f
            map.overlays.add(this)
            routeLine = this
        }
        line.setPoints(points)

        // Start marker (added once, at the first accepted point)
        if (startMarker == null && points.isNotEmpty()) {
            startMarker = Marker(map).apply {
                position = points.first()
                title = getString(R.string.map_start_marker)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                map.overlays.add(this)
            }
        }

        // Current position (blue dot)
        val lat = snapshot.lastLat
        val lng = snapshot.lastLng
        if (lat != null && lng != null) {
            val here = GeoPoint(lat, lng)
            val dot = meMarker ?: Marker(map).apply {
                icon = ContextCompat.getDrawable(requireContext(), R.drawable.bg_my_location_dot)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                setInfoWindow(null)
                map.overlays.add(this)
                meMarker = this
            }
            dot.position = here

            if (following) {
                if (!cameraCentered) {
                    map.controller.setZoom(18.0)
                    map.controller.setCenter(here)
                    cameraCentered = true
                } else {
                    map.controller.animateTo(here)
                }
            }
        }
        map.invalidate()
    }

    private fun updateElapsed() {
        if (view == null) return
        val current = journey ?: return
        val elapsedMs = System.currentTimeMillis() - current.startTimeMillis
        val overdue = elapsedMs > current.expectedDurationMin * 60_000L

        binding.tvElapsed.text = TimeFormat.elapsed(elapsedMs)
        binding.tvElapsed.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (overdue) R.color.safewalk_red else R.color.safewalk_text_primary
            )
        )
        binding.tvWalkNote.setText(if (overdue) R.string.walk_overdue_note else R.string.active_walk_note)
    }

    private fun updateButtons() {
        val ending = viewModel.isEnding.value == true
        binding.btnEndJourney.isEnabled = journey != null && !ending
        binding.btnEndJourney.setText(if (ending) R.string.btn_please_wait else R.string.btn_end_journey)
    }

    private fun confirmEnd() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.walk_end_dialog_title)
            .setMessage(R.string.walk_end_dialog_message)
            .setNegativeButton(R.string.btn_cancel, null)
            .setPositiveButton(R.string.btn_end_journey) { _, _ -> viewModel.end() }
            .show()
    }

    private companion object {
        // Process-wide: avoids asking again every time the screen is reopened
        var notificationsAsked = false
    }
}