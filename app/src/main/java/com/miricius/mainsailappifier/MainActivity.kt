package com.miricius.mainsailappifier // Your package name

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import android.os.Handler
import android.os.Looper
import com.google.android.material.switchmaterial.SwitchMaterial
import android.util.Log
import androidx.core.view.WindowCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.widget.ScrollView // Import ScrollView

class MainActivity : AppCompatActivity() {

    // UI elements declarations
    private lateinit var webView: WebView
    private lateinit var welcomeLayout: LinearLayout
    private lateinit var welcomeIpAddressEditText: EditText
    private lateinit var welcomeConnectButton: Button
    private lateinit var connectionFailedLayout: LinearLayout
    private lateinit var failedIpAddressEditText: EditText
    private lateinit var failedConnectButton: Button

    // Orientation and Settings UI elements (now part of activity_main.xml)
    // IMPORTANT: This now refers to the ScrollView wrapping the settings layout
    private lateinit var orientationSelectionScrollView: ScrollView
    private lateinit var orientationSelectionLayout: LinearLayout // Still keep reference to the inner LinearLayout if needed for internal logic
    private lateinit var btnOrientationLandscape: Button
    private lateinit var btnOrientationPortrait: Button
    private lateinit var btnOrientationAuto: Button
    private lateinit var switchHideNavBar: SwitchMaterial
    private lateinit var switchHideStatusBar: SwitchMaterial
    private lateinit var switchIgnoreNotch: SwitchMaterial // Notch Control Switch
    private lateinit var switchForceScreenOn: SwitchMaterial
    private lateinit var btnSaveAndContinue: Button

    // Keys for SharedPreferences to persist user settings
    private val PREFS_NAME = "MainsailAppPrefs"
    private val LAST_IP_KEY = "last_ip_address"
    private val HAS_COMPLETED_INITIAL_SETUP_KEY = "has_completed_initial_setup"
    private val ORIENTATION_PREF_KEY = "orientation_preference"
    private val HIDE_NAV_BAR_KEY = "hide_nav_bar"
    private val HIDE_STATUS_BAR_KEY = "hide_status_bar"
    private val IGNORE_NOTCH_KEY = "ignore_notch" // Key for Notch Control
    private val FORCE_SCREEN_ON_KEY = "force_screen_on"

    // Timeout related variables for web page loading
    private val connectionTimeoutMs: Long = 15000 // 15 seconds timeout for page load
    private val handler = Handler(Looper.getMainLooper()) // Handler for posting delayed runnables
    private val connectionTimeoutRunnable = Runnable {
        // This runnable is executed if the page doesn't finish loading within connectionTimeoutMs
        // Check if WebView is visible and connection failed layout is not, to avoid premature timeout
        if (webView.visibility == View.VISIBLE && connectionFailedLayout.visibility == View.GONE) {
            webView.stopLoading() // Stop any ongoing loading
            showConnectionFailedScreen("Connection timed out. Printer might be off or IP is incorrect.")
        }
    }

    @SuppressLint("SetJavaScriptEnabled") // Suppress lint warning for JavaScript enabled (common for WebView apps)
    override fun onCreate(savedInstanceState: Bundle?) {
        // Set the theme before calling super.onCreate() to apply it correctly
        setTheme(R.style.Theme_MainsailAppifier)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main) // Inflate the activity's UI from activity_main.xml

        // Initialize ALL UI elements by finding them by their IDs from activity_main.xml
        webView = findViewById(R.id.webView)
        welcomeLayout = findViewById(R.id.welcomeLayout)
        welcomeIpAddressEditText = findViewById(R.id.welcomeIpAddressEditText)
        welcomeConnectButton = findViewById(R.id.welcomeConnectButton)
        connectionFailedLayout = findViewById(R.id.connectionFailedLayout)
        failedIpAddressEditText = findViewById(R.id.failedIpAddressEditText)
        failedConnectButton = findViewById(R.id.failedConnectButton)

        // Initialize the ScrollView and the LinearLayout inside it
        orientationSelectionScrollView = findViewById(R.id.orientationSelectionScrollView)
        orientationSelectionLayout = findViewById(R.id.orientationSelectionLayout) // Reference to the inner LinearLayout

        btnOrientationLandscape = findViewById(R.id.btnOrientationLandscape)
        btnOrientationPortrait = findViewById(R.id.btnOrientationPortrait)
        btnOrientationAuto = findViewById(R.id.btnOrientationAuto)
        switchHideNavBar = findViewById(R.id.switchHideNavBar)
        switchHideStatusBar = findViewById(R.id.switchHideStatusBar)
        switchIgnoreNotch = findViewById(R.id.switchIgnoreNotch) // Initialize notch switch
        switchForceScreenOn = findViewById(R.id.switchForceScreenOn)
        btnSaveAndContinue = findViewById(R.id.btnSaveAndContinue)

        // Set the WebView's background color explicitly to BLACK for a seamless transition
        // This helps prevent a white flash before the web content loads, especially in dark mode.
        webView.setBackgroundColor(Color.BLACK)

        // Configure WebView settings for optimal web content display
        val webSettings: WebSettings = webView.settings
        webSettings.javaScriptEnabled = true // Essential for most modern web applications
        webSettings.domStorageEnabled = true // Enables HTML5 DOM storage (localStorage, sessionStorage)
        webSettings.loadWithOverviewMode = true // Loads the WebView in overview mode, scaling the content to fit
        webSettings.useWideViewPort = true // Makes the WebView use a wide viewport, allowing content to scale
        webSettings.builtInZoomControls = false // Disables default zoom controls
        webSettings.displayZoomControls = false // Hides zoom controls if builtInZoomControls is true
        webSettings.setSupportZoom(false) // Disables pinch-to-zoom functionality

        // Set up the WebViewClient to handle page navigation, errors, and lifecycle events
        webView.webViewClient = object : WebViewClient() {
            // This method is deprecated but still used for older Android versions.
            // It ensures that URLs clicked within the WebView are loaded inside the same WebView.
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                view?.loadUrl(url!!) // Load the URL in the current WebView instance
                return true // Indicate that the host application is handling the URL
            }

            // Handles errors encountered during page loading
            override fun onReceivedError(
                view: WebView?,
                errorCode: Int,
                description: String?,
                failingUrl: String?
            ) {
                super.onReceivedError(view, errorCode, description, failingUrl)
                handler.removeCallbacks(connectionTimeoutRunnable) // Stop the timeout handler
                webView.stopLoading() // Stop any ongoing loading to prevent further errors
                showConnectionFailedScreen("Connection failed: $description") // Show error message to user
                // Attempt to pre-fill the failed IP address for easier retry
                val failingHost = android.net.Uri.parse(failingUrl).host
                failedIpAddressEditText.setText(failingHost ?: "")
            }

            // Called when the page finishes loading
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                handler.removeCallbacks(connectionTimeoutRunnable) // Stop the timeout handler

                // Save the host of the successfully loaded URL as the last IP
                val host = android.net.Uri.parse(url).host
                if (host != null) {
                    saveLastIp(host)
                }

                // Determine which screen to show next based on initial setup status
                if (!hasCompletedInitialSetup()) {
                    showOrientationSelectionScreen() // Show settings if not completed
                } else {
                    // If setup is complete, hide all overlay layouts and show the WebView
                    welcomeLayout.visibility = View.GONE
                    connectionFailedLayout.visibility = View.GONE
                    orientationSelectionScrollView.visibility = View.GONE // Use ScrollView here
                    webView.visibility = View.VISIBLE
                }
            }

            // Called when the page starts loading
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                // Hide other layouts and show WebView as soon as loading begins
                welcomeLayout.visibility = View.GONE
                connectionFailedLayout.visibility = View.GONE
                orientationSelectionScrollView.visibility = View.GONE // Use ScrollView here
                webView.visibility = View.VISIBLE

                // Start the connection timeout counter
                handler.postDelayed(connectionTimeoutRunnable, connectionTimeoutMs)
            }
        }

        // Set up initial screen based on whether initial setup has been completed
        if (!hasCompletedInitialSetup()) {
            showWelcomeScreen() // Show welcome screen for first-time users
        } else {
            applyAllPreferences() // Apply saved preferences
            loadMainsail(loadLastIp()) // Load the last saved Mainsail IP
        }

        // Set up the Connect button click listener for the welcome screen
        welcomeConnectButton.setOnClickListener {
            val enteredIp = welcomeIpAddressEditText.text.toString().trim()
            if (enteredIp.isNotEmpty()) {
                loadMainsail(enteredIp) // Load Mainsail with the entered IP
            } else {
                Toast.makeText(this, "Please enter an IP address.", Toast.LENGTH_SHORT).show()
            }
        }

        // Set up the Retry Connect button click listener for the failed screen
        failedConnectButton.setOnClickListener {
            val enteredIp = failedIpAddressEditText.text.toString().trim()
            if (enteredIp.isNotEmpty()) {
                loadMainsail(enteredIp) // Retry loading Mainsail with the entered IP
            } else {
                Toast.makeText(this, "Please enter an IP address.", Toast.LENGTH_SHORT).show()
            }
        }

        // Set up listeners for Orientation Selection screen buttons
        btnOrientationLandscape.setOnClickListener {
            saveOrientationPreference(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
            highlightOrientationButton(btnOrientationLandscape)
            Toast.makeText(this, "Landscape selected", Toast.LENGTH_SHORT).show()
        }
        btnOrientationPortrait.setOnClickListener {
            saveOrientationPreference(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
            highlightOrientationButton(btnOrientationPortrait)
            Toast.makeText(this, "Portrait selected", Toast.LENGTH_SHORT).show()
        }
        btnOrientationAuto.setOnClickListener {
            saveOrientationPreference(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) // Unspecified allows auto-rotation
            highlightOrientationButton(btnOrientationAuto)
            Toast.makeText(this, "Auto-detect selected", Toast.LENGTH_SHORT).show()
        }

        // Set up Save and Continue button listener for the orientation screen
        btnSaveAndContinue.setOnClickListener {
            // Save UI visibility, notch, and force screen on preferences based on switch states
            saveUiVisibilityPreferences(
                switchHideNavBar.isChecked,
                switchHideStatusBar.isChecked,
                switchIgnoreNotch.isChecked, // Save notch switch state
                switchForceScreenOn.isChecked
            )
            markInitialSetupComplete() // Mark setup as complete

            applyAllPreferences() // Apply the newly saved preferences
            orientationSelectionScrollView.visibility = View.GONE // Use ScrollView here
            webView.visibility = View.VISIBLE // Show WebView
            loadMainsail(loadLastIp()) // Load Mainsail with the last saved IP
        }

        // Apply UI visibility settings initially and re-apply if system UI changes (e.g., user swipes down status bar)
        setImmersiveMode() // Apply the saved immersive mode settings
        window.decorView.setOnSystemUiVisibilityChangeListener { visibility ->
            // If system UI (status bar, nav bar) becomes visible, re-enter immersive mode
            if (visibility and View.SYSTEM_UI_FLAG_FULLSCREEN == 0) {
                setImmersiveMode()
            }
        }
    }

    // Helper function to show the welcome screen and load the last saved IP
    private fun showWelcomeScreen() {
        welcomeLayout.visibility = View.VISIBLE
        welcomeLayout.bringToFront() // Bring to front to ensure it's on top of other layouts
        connectionFailedLayout.visibility = View.GONE
        orientationSelectionScrollView.visibility = View.GONE // Use ScrollView here
        webView.visibility = View.GONE
        welcomeIpAddressEditText.setText(loadLastIp()) // Pre-fill with last IP
    }

    // Helper function to show the connection failed screen with a given message
    private fun showConnectionFailedScreen(message: String) {
        // Post to handler to ensure UI updates are on the main thread
        handler.post {
            welcomeLayout.visibility = View.GONE
            webView.visibility = View.GONE
            orientationSelectionScrollView.visibility = View.GONE // Use ScrollView here
            connectionFailedLayout.visibility = View.VISIBLE
            connectionFailedLayout.bringToFront()
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
        }
    }

    // Helper function to show the orientation and settings selection screen
    private fun showOrientationSelectionScreen() {
        welcomeLayout.visibility = View.GONE
        connectionFailedLayout.visibility = View.GONE
        webView.visibility = View.GONE
        orientationSelectionScrollView.visibility = View.VISIBLE // Use ScrollView here
        orientationSelectionScrollView.bringToFront() // Bring ScrollView to front

        // Load previously saved UI settings into the switches for user review/modification
        switchHideNavBar.isChecked = loadHideNavBarPreference()
        switchHideStatusBar.isChecked = loadHideStatusBarPreference()
        switchIgnoreNotch.isChecked = loadIgnoreNotchPreference() // Load notch switch state
        switchForceScreenOn.isChecked = loadForceScreenOnPreference()

        // Highlight the currently selected orientation button based on saved preference
        when (loadOrientationPreference()) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE -> highlightOrientationButton(btnOrientationLandscape)
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> highlightOrientationButton(btnOrientationPortrait)
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED -> highlightOrientationButton(btnOrientationAuto)
            else -> {
                // Default to auto-detect if no valid preference is found
                highlightOrientationButton(btnOrientationAuto)
                saveOrientationPreference(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
            }
        }
    }

    // Function to load the Mainsail URL in the WebView
    private fun loadMainsail(ipAddress: String) {
        // Ensure only WebView is visible when loading
        welcomeLayout.visibility = View.GONE
        connectionFailedLayout.visibility = View.GONE
        orientationSelectionScrollView.visibility = View.GONE // Use ScrollView here
        webView.visibility = View.VISIBLE

        // Prepend "http://" if the IP address doesn't already start with a protocol
        val url = if (ipAddress.startsWith("http://") || ipAddress.startsWith("https://")) {
            ipAddress
        } else {
            "http://$ipAddress"
        }
        webView.loadUrl(url)
    }

    // Function to save the last successfully connected IP address using SharedPreferences
    private fun saveLastIp(ipAddress: String) {
        val sharedPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        with(sharedPrefs.edit()) {
            putString(LAST_IP_KEY, ipAddress)
            apply() // Apply changes asynchronously
        }
    }

    // Function to load the last saved IP address from SharedPreferences
    private fun loadLastIp(): String {
        val sharedPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        return sharedPrefs.getString(LAST_IP_KEY, "") ?: "" // Return empty string if not found
    }

    // Function to check if the initial setup (orientation/UI settings) has been completed
    private fun hasCompletedInitialSetup(): Boolean {
        val sharedPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        return sharedPrefs.getBoolean(HAS_COMPLETED_INITIAL_SETUP_KEY, false)
    }

    // Function to mark the initial setup as complete in SharedPreferences
    private fun markInitialSetupComplete() {
        val sharedPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        with(sharedPrefs.edit()) {
            putBoolean(HAS_COMPLETED_INITIAL_SETUP_KEY, true)
            apply()
        }
    }

    // Function to save the preferred screen orientation
    private fun saveOrientationPreference(orientation: Int) {
        val sharedPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        with(sharedPrefs.edit()) {
            putInt(ORIENTATION_PREF_KEY, orientation)
            apply()
        }
    }

    // Function to load the preferred screen orientation
    private fun loadOrientationPreference(): Int {
        val sharedPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        // Default to UNSPECIFIED (auto-detect) if no preference is saved
        return sharedPrefs.getInt(ORIENTATION_PREF_KEY, ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
    }

    // Function to apply the saved orientation to the activity
    private fun applyOrientation(orientation: Int) {
        requestedOrientation = orientation
    }

    // Function to save UI visibility (nav bar, status bar, notch) and force screen on preferences
    private fun saveUiVisibilityPreferences(hideNav: Boolean, hideStatus: Boolean, ignoreNotch: Boolean, forceScreenOn: Boolean) {
        val sharedPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        with(sharedPrefs.edit()) {
            putBoolean(HIDE_NAV_BAR_KEY, hideNav)
            putBoolean(HIDE_STATUS_BAR_KEY, hideStatus)
            putBoolean(IGNORE_NOTCH_KEY, ignoreNotch) // Save notch preference
            putBoolean(FORCE_SCREEN_ON_KEY, forceScreenOn)
            apply()
        }
    }

    // Functions to load UI visibility and force screen on preferences
    private fun loadHideNavBarPreference(): Boolean {
        val sharedPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        return sharedPrefs.getBoolean(HIDE_NAV_BAR_KEY, true) // Default to true (hide nav bar)
    }

    private fun loadHideStatusBarPreference(): Boolean {
        val sharedPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        return sharedPrefs.getBoolean(HIDE_STATUS_BAR_KEY, true) // Default to true (hide status bar)
    }

    // Function to load Ignore Notch preference
    private fun loadIgnoreNotchPreference(): Boolean {
        val sharedPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        return sharedPrefs.getBoolean(IGNORE_NOTCH_KEY, true) // Default to true (ignore notch, i.e., draw into it)
    }

    // Function to load Force Screen On preference
    private fun loadForceScreenOnPreference(): Boolean {
        val sharedPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        return sharedPrefs.getBoolean(FORCE_SCREEN_ON_KEY, true) // Default to true (keep screen on)
    }

    // Function to apply all saved preferences (orientation, UI visibility, notch, force screen on)
    private fun applyAllPreferences() {
        Log.d("MainActivity", "Applying all preferences...")
        applyOrientation(loadOrientationPreference())
        applyUiVisibility()
        applyNotchSetting() // Apply notch setting
        applyForceScreenOn()
    }

    // Function to highlight the selected orientation button with a simple animation
    private fun highlightOrientationButton(selectedButton: Button) {
        val buttons = listOf(btnOrientationLandscape, btnOrientationPortrait, btnOrientationAuto)
        val selectedColor = Color.parseColor("#FF0000") // Mainsail Red
        val defaultColor = resources.getColor(R.color.purple_500, theme) // Assuming purple_500 is your default button color

        for (button in buttons) {
            if (button == selectedButton) {
                // Animate selected button for visual feedback
                button.animate()
                    .scaleX(0.95f) // Slightly shrink
                    .scaleY(0.95f)
                    .alpha(1.0f) // Full opacity
                    .setDuration(150)
                    .withEndAction {
                        button.animate()
                            .scaleX(1.0f) // Return to original size
                            .scaleY(1.0f)
                            .setDuration(150)
                            .start()
                    }
                    .start()
                button.backgroundTintList = android.content.res.ColorStateList.valueOf(selectedColor)
            } else {
                // Reset other buttons
                button.animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .alpha(0.5f) // Reduce opacity for unselected buttons
                    .setDuration(150)
                    .start()
                button.backgroundTintList = android.content.res.ColorStateList.valueOf(defaultColor)
            }
        }
    }

    // Function to apply UI visibility settings (hiding navigation and status bars)
    @Suppress("DEPRECATION") // Suppress deprecation warning for SYSTEM_UI_FLAG_*
    private fun applyUiVisibility() {
        // For older Android versions (API < 30)
        var uiOptions = window.decorView.systemUiVisibility

        // Clear existing flags related to navigation and fullscreen to ensure clean application
        uiOptions = uiOptions and View.SYSTEM_UI_FLAG_HIDE_NAVIGATION.inv()
        uiOptions = uiOptions and View.SYSTEM_UI_FLAG_FULLSCREEN.inv()

        if (loadHideNavBarPreference()) {
            uiOptions = uiOptions or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION // Hide navigation bar
        }

        if (loadHideStatusBarPreference()) {
            uiOptions = uiOptions or View.SYSTEM_UI_FLAG_FULLSCREEN // Hide status bar
        }

        // Enable sticky immersive mode (bars reappear with a swipe, then hide again)
        uiOptions = uiOptions or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        window.decorView.systemUiVisibility = uiOptions

        // For modern Android versions (API 30+) using WindowInsetsController
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val controller = window.insetsController
            if (controller != null) {
                if (loadHideNavBarPreference()) {
                    controller.hide(WindowInsets.Type.navigationBars()) // Hide navigation bars
                } else {
                    controller.show(WindowInsets.Type.navigationBars()) // Show navigation bars
                }

                if (loadHideStatusBarPreference()) {
                    controller.hide(WindowInsets.Type.statusBars()) // Hide status bars
                } else {
                    controller.show(WindowInsets.Type.statusBars()) // Show status bars
                }
                // Set behavior for system bars (e.g., they transiently show on swipe)
                controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    // Function to apply notch display setting (API 28+)
    private fun applyNotchSetting() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) { // Check for API 28 (Android 9) or higher
            val layoutParams = window.attributes
            if (loadIgnoreNotchPreference()) {
                // If true, draw content into the notch area (edge-to-edge)
                // This tells the system not to fit the decor view to system windows, allowing drawing behind them.
                WindowCompat.setDecorFitsSystemWindows(window, false)
                // This mode allows the window to extend into the display cutout area.
                layoutParams.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            } else {
                // If false, force content to stay under the notch, leaving blank space
                // This tells the system to fit the decor view to system windows, adding padding for system bars/cutouts.
                WindowCompat.setDecorFitsSystemWindows(window, true)
                // This mode prevents the window from extending into the display cutout area.
                layoutParams.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER
            }
            window.attributes = layoutParams // Apply the updated window attributes
            Log.d("MainActivity", "Notch setting applied. IgnoreNotch: ${loadIgnoreNotchPreference()}")
            // Request insets to be re-applied to all views, including WebView, to ensure padding updates.
            // This is crucial for views to correctly react to changes in system bar visibility or cutout modes.
            ViewCompat.requestApplyInsets(window.decorView)
        }
    }

    // Function to apply the "Force Screen Always On" setting
    private fun applyForceScreenOn() {
        if (loadForceScreenOnPreference()) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) // Keep the screen on
            Log.d("MainActivity", "Screen kept on.")
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) // Allow screen to turn off
            Log.d("MainActivity", "Screen allowed to turn off.")
        }
    }

    // Helper function to set immersive mode by applying all relevant UI settings
    private fun setImmersiveMode() {
        applyUiVisibility()
        applyNotchSetting() // Apply notch setting
        applyForceScreenOn()
    }

    // Handle back button presses for WebView navigation or exiting the app
    override fun onBackPressed() {
        // If WebView can go back and is currently visible, navigate back in WebView history
        if (webView.canGoBack() && webView.visibility == View.VISIBLE) {
            webView.goBack()
        } else if (welcomeLayout.visibility == View.VISIBLE || connectionFailedLayout.visibility == View.VISIBLE || orientationSelectionScrollView.visibility == View.VISIBLE) {
            // If any of the overlay screens are visible, allow default back press behavior (exit app)
            super.onBackPressed()
        } else {
            // If WebView is visible but cannot go back, allow default back press behavior (exit app)
            super.onBackPressed()
        }
    }
}
