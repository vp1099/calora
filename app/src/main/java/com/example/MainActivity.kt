package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.notifications.WeightReminderScheduler
import com.example.ui.navigation.CaloraApp
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.CaloraTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    private val openWeightLogSignal = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)
        consumeWeightLogIntent(intent)

        enableEdgeToEdge()

        setContent {
            CaloraTheme {
                var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
                val shouldOpenWeightLog by openWeightLogSignal

                DisposableEffect(Unit) {
                    val listener = FirebaseAuth.AuthStateListener { auth ->
                        currentUser = auth.currentUser
                    }
                    Firebase.auth.addAuthStateListener(listener)
                    onDispose {
                        Firebase.auth.removeAuthStateListener(listener)
                    }
                }

                val user = currentUser
                if (user == null) {
                    AuthScreen(
                        onAuthSuccess = {
                            currentUser = Firebase.auth.currentUser
                        },
                    )
                } else {
                    key(user.uid) {
                        CaloraApp(
                            currentUserId = user.uid,
                            userDisplayName = user.displayName.orEmpty(),
                            userEmail = user.email,
                            openWeightLogOnLaunch = shouldOpenWeightLog,
                            onWeightLogLaunchConsumed = { openWeightLogSignal.value = false },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeWeightLogIntent(intent)
    }

    private fun consumeWeightLogIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(WeightReminderScheduler.EXTRA_OPEN_WEIGHT_LOG, false) == true) {
            openWeightLogSignal.value = true
            intent.removeExtra(WeightReminderScheduler.EXTRA_OPEN_WEIGHT_LOG)
        }
    }
}
