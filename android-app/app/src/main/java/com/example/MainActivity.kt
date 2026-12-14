package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.data.JobAlertRepository
import com.example.data.ai.configureAppCheck
import com.example.notify.BackgroundFeedSyncService
import com.example.notify.ReminderAlarmReceiver
import com.example.ui.JobAlertApp
import com.example.ui.viewmodel.JobAlertViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before any UI, ViewModel, or Firebase calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        ReminderAlarmReceiver.ensureChannel(this)
        BackgroundFeedSyncService.schedulePeriodicSync(this)

        val repository = JobAlertRepository(applicationContext)
        val viewModel = ViewModelProvider(
            this,
            JobAlertViewModel.factory(repository)
        )[JobAlertViewModel::class.java]

        val initialFamilyId = intent?.getStringExtra("open_family_id")

        setContent {
            JobAlertApp(
                viewModel = viewModel,
                initialFamilyId = initialFamilyId
            )
        }
    }
}
