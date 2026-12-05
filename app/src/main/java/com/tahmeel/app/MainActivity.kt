package com.tahmeel.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.tahmeel.app.ui.MainScreen
import com.tahmeel.app.ui.TahmeelTheme

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleShare(intent)
        addOnNewIntentListener { handleShare(it) }

        setContent {
            TahmeelTheme {
                // الواجهة من اليمين للشمال دايماً حتى لو لغة الموبايل إنجليزي
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    MainScreen(vm)
                }
            }
        }
    }

    /** لما المستخدم يعمل "مشاركة" للينك من يوتيوب أو أي تطبيق تاني. */
    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val link = extractUrl(intent.getStringExtra(Intent.EXTRA_TEXT)) ?: return
        vm.url = link
        vm.fetch()
    }
}
