package ir.mounes.quran

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import ir.mounes.quran.ui.MounesApp
import ir.mounes.quran.ui.theme.MounesTheme






class MainActivity : ComponentActivity() {

    private lateinit var viewModel: AppViewModel
    private var lastBackPressAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel = ViewModelProvider(this)[AppViewModel::class.java]
        handleOpenDailyIntent(intent)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val now = SystemClock.elapsedRealtime()
                if (lastBackPressAt != 0L && now - lastBackPressAt <= DOUBLE_BACK_INTERVAL_MS) {
                    lastBackPressAt = 0L
                    finish()
                } else {
                    lastBackPressAt = now
                    Toast.makeText(
                        this@MainActivity,
                        "برای خروج، دوباره دکمه بازگشت را بزنید",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        })
        setContent {
            MounesTheme(viewModel.settings) {
                MounesApp(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOpenDailyIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        
        viewModel.checkDailyVerse()
        viewModel.refreshNotificationPermission()
        
        viewModel.rescheduleNotifications()
    }

    private fun handleOpenDailyIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(NotificationScheduler.EXTRA_OPEN_DAILY, false) == true) {
            
            intent.removeExtra(NotificationScheduler.EXTRA_OPEN_DAILY)
            viewModel.selectedTab = 0
            viewModel.checkDailyVerse()
        }
    }

    companion object {
        private const val DOUBLE_BACK_INTERVAL_MS = 2000L
    }
}
