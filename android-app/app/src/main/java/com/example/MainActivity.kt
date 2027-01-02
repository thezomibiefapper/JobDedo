package com.example

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.data.JobAlertRepository
import com.example.data.ai.configureAppCheck
import com.example.data.cloud.fetchFreshGoogleIdToken
import com.example.notify.FeedSyncScheduler
import com.example.notify.ReminderAlarmReceiver
import com.example.ui.JobAlertApp
import com.example.ui.viewmodel.JobAlertViewModel
import java.lang.ref.WeakReference

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: JobAlertViewModel
    private val deepLinkFamilyId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before any UI, ViewModel, or Firebase calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        ReminderAlarmReceiver.ensureChannel(this)
        FeedSyncScheduler.schedulePeriodicSync(this)

        val appContext = applicationContext
        val credentialManager = CredentialManager.create(appContext)
        // Instantiate repository lazily inside Factory without capturing any Activity instance.
        viewModel = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return JobAlertViewModel(
                        repository = JobAlertRepository(appContext),
                        freshGoogleIdTokenProvider = {
                            val liveContext = currentActivityRef.get() ?: appContext
                            fetchFreshGoogleIdToken(liveContext, credentialManager)
                        }
                    ) as T
                }
            }
        )[JobAlertViewModel::class.java]

        if (savedInstanceState == null) {
            deepLinkFamilyId.value = intent?.getStringExtra("open_family_id")
        }

        setContent {
            JobAlertApp(
                viewModel = viewModel,
                initialFamilyId = deepLinkFamilyId.value
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("open_family_id")?.let { famId ->
            deepLinkFamilyId.value = famId
        }
    }

    override fun onStart() {
        super.onStart()
        currentActivityRef = WeakReference(this)
        if (::viewModel.isInitialized) {
            viewModel.startForegroundSyncPulse()
        }
    }

    override fun onStop() {
        if (currentActivityRef.get() === this) {
            currentActivityRef = WeakReference(null)
        }
        if (::viewModel.isInitialized) {
            viewModel.stopForegroundSyncPulse()
        }
        super.onStop()
    }

    companion object {
        @Volatile
        private var currentActivityRef: WeakReference<Activity> = WeakReference(null)
    }
}
