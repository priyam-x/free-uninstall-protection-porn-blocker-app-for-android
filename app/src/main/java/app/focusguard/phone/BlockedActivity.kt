package app.focusguard.phone

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** "Sorry" screen shown over a blocked page or app. One Close button, which goes home. */
class BlockedActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Theme.BG
        window.navigationBarColor = Theme.BG
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        val page = intent.getBooleanExtra(EXTRA_PAGE, false)
        val word = intent.getBooleanExtra(EXTRA_WORD, false)
        val timed = intent.getBooleanExtra(EXTRA_TIMED, false)
        val social = intent.getStringExtra(EXTRA_SOCIAL)

        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Theme.BG)
            fitsSystemWindows = true
            setPadding(px(24), px(24), px(24), px(28))
        }
        val middle = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        middle.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_fg)
        }, LinearLayout.LayoutParams(px(170), px(170)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        middle.addView(TextView(this).apply {
            text = if (social != null) "Sorry, $social is blocked." else if (page) "Sorry, this page is blocked." else if (word) "Sorry, this is blocked." else if (timed) "Sorry, this app is blocked right now." else "Sorry, this app is blocked."
            textSize = 26f; setTextColor(Theme.TEXT); gravity = Gravity.CENTER
            setPadding(0, px(24), 0, px(6))
        })
        middle.addView(TextView(this).apply {
            text = "Priyamx Blocker is active"
            textSize = 15f; setTextColor(Theme.MUTED); gravity = Gravity.CENTER
        })
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            background = Theme.box(Theme.CARD, (1 * dp).toInt(), Theme.LINE)
            setPadding(px(18), px(18), px(18), px(18))
        }
        card.addView(TextView(this).apply {
            text = "Why blocked?"
            textSize = 15f; setTextColor(Theme.ORANGE); gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
        })
        card.addView(TextView(this).apply {
            text = when {
                social != null -> "You chose to block $social.\nThe rest of the app still works."
                page -> "Uninstall protection is on.\nAll Priyamx Blocker settings are protected until the lock ends."
                timed -> "This is a time you chose to block it.\nIt opens again when that time ends."
                word -> "A blocked word was found.\nYou chose this for a reason."
                else -> "This app is on your blocked list.\nYou chose this for a reason."
            }
            textSize = 17f; setTextColor(Theme.TEXT); gravity = Gravity.CENTER
            setPadding(0, px(8), 0, 0)
        })
        val store = Store(this)
        val lock = store.lock()
        if (lock != null && lock.delayMinutes <= 0) {
            card.addView(TextView(this).apply {
                text = "TIME LEFT"; textSize = 13f; setTextColor(Theme.ORANGE); gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD); letterSpacing = 0.1f
                setPadding(0, px(16), 0, 0)
            })
            val clock = TextView(this).apply {
                textSize = 30f; setTextColor(Theme.TEXT); gravity = Gravity.CENTER
                typeface = Typeface.MONOSPACE; setTypeface(typeface, Typeface.BOLD)
            }
            card.addView(clock)
            tick = object : Runnable {
                override fun run() {
                    clock.text = app.focusguard.phone.core.Texts.countdown(lock.unlockUtc - store.screenNow())
                    clock.postDelayed(this, 1000)
                }
            }
            clock.post(tick!!)
            ticker = clock
        }
        val until = lock?.let { s ->
            if (s.delayMinutes > 0) "Turning it off takes ${app.focusguard.phone.core.Texts.duration(s.delayMinutes)} of waiting." else "Locked until ${Ui.date(s.unlockUtc)}."
        }
        if (until != null) card.addView(TextView(this).apply {
            text = until; textSize = 14f; setTextColor(Theme.MUTED); gravity = Gravity.CENTER
            setPadding(0, px(10), 0, 0)
        })
        middle.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = px(28) })
        screen.addView(middle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        screen.addView(Button(this).apply {
            text = "CLOSE"
            Theme.style(this, dp, main = true)
            setTextColor(Color.BLACK)
            background = Theme.box(Theme.ORANGE)
            setOnClickListener { goHome() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        setContentView(screen)
    }

    private var tick: Runnable? = null
    private var ticker: TextView? = null

    override fun onDestroy() {
        tick?.let { ticker?.removeCallbacks(it) }
        super.onDestroy()
    }

    private fun goHome() {
        // Without the Screen guard nothing pressed Back: the status or reel is still open underneath, and
        // the app would be covered again and again. Start it fresh on its first page instead.
        val reopen = intent.getStringExtra(EXTRA_REOPEN)
        if (reopen != null) {
            try {
                packageManager.getLaunchIntentForPackage(reopen)?.let {
                    startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                    finish()
                    return
                }
            } catch (e: Exception) { }
        }
        try {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { }
        finish()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    companion object { const val EXTRA_PAGE = "page"; const val EXTRA_WORD = "word"; const val EXTRA_SOCIAL = "social"; const val EXTRA_TIMED = "timed"; const val EXTRA_REOPEN = "reopen" }

    @Deprecated("Back goes home, not back to the blocked page.")
    override fun onBackPressed() = goHome()
}
