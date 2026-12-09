package com.safewalk.app.activities

import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
import com.safewalk.app.R
import com.safewalk.app.databinding.ActivityMainBinding
import com.safewalk.app.repositories.AuthRepository
import com.safewalk.app.services.AlertSaveStatus
import com.safewalk.app.services.MovementAlertCenter
import com.safewalk.app.services.MovementAlertState

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val topLevelDestinations = setOf(
        R.id.homeFragment,
        R.id.historyFragment,
        R.id.settingsFragment
    )

    // While the alert is on screen, Back must not hide it: the user has to answer
    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = Unit
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Keep content out of the status bar, navigation bar and keyboard
        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        val overlayPadding = (24 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(binding.alertOverlay) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(
                overlayPadding + bars.left,
                overlayPadding + bars.top,
                overlayPadding + bars.right,
                overlayPadding + bars.bottom
            )
            insets
        }

        val navHost = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHost.navController

        binding.bottomNav.setOnItemSelectedListener { item ->
            if (navController.currentDestination?.id != item.itemId) {
                navController.navigate(item.itemId, null, navOptions {
                    launchSingleTop = true
                    popUpTo(R.id.homeFragment) { inclusive = false }
                })
            }
            true
        }

        navController.addOnDestinationChangedListener { _, destination, _ ->
            val isTopLevel = destination.id in topLevelDestinations
            binding.bottomNav.isVisible = isTopLevel
            if (isTopLevel) {
                binding.bottomNav.menu.findItem(destination.id)?.isChecked = true
            }
            val bgColor = if (destination.id == R.id.sosFragment) R.color.safewalk_red else R.color.safewalk_navy
            binding.main.setBackgroundColor(ContextCompat.getColor(this, bgColor))
        }

        onBackPressedDispatcher.addCallback(this, backCallback)
        binding.btnAlertOk.setOnClickListener { MovementAlertCenter.dismiss(applicationContext) }
        binding.btnAlertSos.setOnClickListener { openSosFromAlert(navController) }
        MovementAlertCenter.state.observe(this) { state -> renderAlert(state) }
    }

    private fun openSosFromAlert(navController: NavController) {
        val eventId = (MovementAlertCenter.state.value as? MovementAlertState.Expired)?.eventId
        MovementAlertCenter.dismiss(applicationContext)
        if (!AuthRepository().isLoggedIn) return
        if (navController.currentDestination?.id == R.id.sosFragment) return
        val args = eventId?.let { bundleOf("eventId" to it) }
        navController.navigate(R.id.sosFragment, args)
    }

    private fun renderAlert(state: MovementAlertState) {
        val visible = state !is MovementAlertState.Idle
        binding.alertOverlay.isVisible = visible
        binding.alertOverlay.keepScreenOn = visible
        backCallback.isEnabled = visible

        when (state) {
            is MovementAlertState.Idle -> Unit
            is MovementAlertState.Countdown -> {
                binding.tvAlertTitle.setText(
                    if (state.isTest) R.string.alert_title_test else R.string.alert_title_countdown
                )
                binding.tvAlertCountdown.isVisible = true
                binding.tvAlertCountdown.text = state.secondsLeft.toString()
                binding.tvAlertMessage.setText(R.string.alert_message_countdown)
                binding.tvAlertSave.isVisible = false
                binding.btnAlertOk.setText(R.string.alert_btn_ok)
                binding.btnAlertSos.setText(R.string.alert_btn_help)
                binding.btnAlertSos.isVisible = !state.isTest
            }
            is MovementAlertState.Expired -> {
                binding.tvAlertTitle.setText(
                    if (state.isTest) R.string.alert_title_test else R.string.alert_title_expired
                )
                binding.tvAlertCountdown.isVisible = false
                binding.tvAlertMessage.setText(
                    if (state.isTest) R.string.alert_message_expired_test else R.string.alert_message_expired
                )
                binding.btnAlertOk.setText(R.string.alert_btn_dismiss)
                binding.btnAlertSos.setText(R.string.alert_btn_open_sos)
                binding.btnAlertSos.isVisible = !state.isTest
                binding.tvAlertSave.isVisible = state.save != AlertSaveStatus.NOT_APPLICABLE
                when (state.save) {
                    AlertSaveStatus.SAVING -> binding.tvAlertSave.setText(R.string.sos_log_saving)
                    AlertSaveStatus.SAVED -> binding.tvAlertSave.setText(R.string.sos_log_saved)
                    AlertSaveStatus.FAILED -> binding.tvAlertSave.setText(R.string.sos_log_failed)
                    AlertSaveStatus.NOT_APPLICABLE -> Unit
                }
            }
        }
    }
}