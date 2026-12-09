package live.royalcyber.tv

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ViewFlipper
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

import org.json.JSONArray

import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

class MainActivity : AppCompatActivity() {

    // ---------------------------------------------------------
    // OTT DATA MODEL
    // ---------------------------------------------------------

    data class OttPlatform(
        val name: String,
        val logo: String,
        val url: String
    )

    data class HeroSlide(
        val title: String,
        val category: String,
        val year: String,
        val duration: String,
        val imageUrl: String,
        val url: String
    )

    // ---------------------------------------------------------
    // VIEWS
    // ---------------------------------------------------------

    private lateinit var mainScrollView: ScrollView
    private lateinit var headerLayout: View
    private lateinit var bottomNavigation: View

    private lateinit var homePage: View
    private lateinit var liveTvPage: View
    private lateinit var exploreLiveButton: View

    private lateinit var exploreContainer: LinearLayout
    private lateinit var ottContainer: LinearLayout
    private lateinit var recentContainer: LinearLayout
    private lateinit var genresContainer: LinearLayout
    private lateinit var languagesContainer: LinearLayout

    private lateinit var playerView: PlayerView
    private lateinit var playerContainer: View
    private lateinit var currentChannelPanel: View
    private lateinit var currentChannelName: TextView
    private lateinit var channelTitle: TextView
    private lateinit var channelRecycler: RecyclerView

    private lateinit var searchButton: ImageButton
    private lateinit var searchBox: EditText
    private lateinit var fullscreenButton: ImageButton

    private lateinit var footerLayout: View
    private lateinit var footerFacebook: ImageView
    private lateinit var footerYoutube: ImageView
    private lateinit var footerInstagram: ImageView
    private lateinit var footerTiktok: ImageView

    private lateinit var playerControls: View
    private lateinit var playPauseButton: TextView
    private lateinit var rewindButton: TextView
    private lateinit var forwardButton: TextView
    private lateinit var liveText: TextView

    private lateinit var channelAdapter: ChannelAdapter

    private var player: ExoPlayer? = null
    private var currentChannel: Channel? = null
    private var channels: List<Channel> = emptyList()

    private var isFullscreen = false
    private var searchWasVisible = false
    private var updateCheckStarted = false

    // OTT WebView
    private var ottWebView: WebView? = null
    private var ottWebContainer: LinearLayout? = null
    private var searchResultsContainer: LinearLayout? = null
    private var heroFlipper: ViewFlipper? = null
    private var heroDots: LinearLayout? = null
    private var heroSlideIndex = 0
    private var ottPlatforms: List<OttPlatform> = emptyList()
    private var searchReturnToLive = false

    private val heroSlideRunnable = object : Runnable {
        override fun run() {
            val flipper = heroFlipper ?: return
            if (flipper.childCount > 1 && !isFinishing && !isDestroyed) {
                flipper.showNext()
                heroSlideIndex = flipper.displayedChild
                updateHeroDots()
                handler.postDelayed(this, 5000L)
            }
        }
    }

    private val heroSlides = listOf(
        HeroSlide("Featured Movie 01", "Movie", "2026", "Movie", "", ""),
        HeroSlide("Featured Web Series 02", "Web Series", "2026", "Series", "", ""),
        HeroSlide("Live TV", "Live TV", "LIVE", "24/7", "", ""),
        HeroSlide("Featured Movie 04", "Movie", "2026", "Movie", "", ""),
        HeroSlide("Featured Web Series 05", "Web Series", "2026", "Series", "", ""),
        HeroSlide("Featured Movie 06", "Movie", "2026", "Movie", "", "")
    )

    private val normalPlayerHeight = 220
    private var bottomNavigationBaseHeight = 76

    private val handler = Handler(Looper.getMainLooper())

    private val isAndroidTV: Boolean
        get() = packageManager.hasSystemFeature(
            PackageManager.FEATURE_LEANBACK
        )

    private val notificationPrefsName =
        "royalcyber_notification_prefs"

    private val knownChannelsKey = "known_channels"
    private val pendingNotificationsKey = "pending_notifications"

    private val hideControlsRunnable = Runnable {
        if (
            ::playerControls.isInitialized &&
            !isFullscreen &&
            !isFinishing &&
            !isDestroyed
        ) {
            playerControls.visibility = View.GONE
        }
    }

    // ---------------------------------------------------------
    // URL SETTINGS
    // ---------------------------------------------------------

    private val baseMovieSite =
        "https://7pcc2y.movielinkbd.de"

    private val channelsJsonUrl =
        "https://raw.githubusercontent.com/royalcyber7r/RoyalCyberTV/main/assets/channels.json"

    private val ottJsonUrl =
        "https://raw.githubusercontent.com/royalcyber7r/RoyalCyberTV/main/assets/ott-platform.json"

    private val exploreUrls = linkedMapOf(
        "Live TV" to "",
        "Movie" to "",
        "Web Series" to "",
        "Romance" to "",
        "Kids" to "",
        "WWE" to "",
        "Anime" to "",
        "Music" to ""
    )

    private val recentUrls = linkedMapOf(
        "Movie" to "",
        "Web Series" to "",
        "Romance" to "",
        "Kids" to "",
        "WWE" to "",
        "Anime" to "",
        "Music" to ""
    )

    private val genreUrls = linkedMapOf(
        "ACTION" to "/genre/action",
        "ADVENTURE" to "/genre/adventure",
        "ANIMATION" to "/genre/animation",
        "BIOGRAPHICAL" to "/genre/biographical",
        "COMEDY" to "/genre/comedy",
        "CRIME" to "/genre/crime",
        "DOCUMENTARY" to "/genre/documentary",
        "DRAMA" to "/genre/drama",
        "FAMILY" to "/genre/family",
        "FANTASY" to "/genre/fantasy",
        "HISTORICAL" to "/genre/historical",
        "HORROR" to "/genre/horror",
        "MUSIC" to "/genre/music",
        "MUSICAL" to "/genre/musical",
        "MYSTERY" to "/genre/mystery",
        "ROMANCE" to "/genre/romance",
        "SCI-FI" to "/genre/sci-fi",
        "SPORTS" to "/genre/sports",
        "FIFA" to "/fifa",
        "SUPERHERO" to "/genre/superhero",
        "SURVIVAL" to "/genre/survival",
        "SUSPENSE" to "/genre/suspense",
        "THRILLER" to "/genre/thriller",
        "WAR" to "/genre/war"
    )

    private val languageUrls = linkedMapOf(
        "BANGLA" to "/language/bangla",
        "BANGLA DUBBED" to "/language/bangla-dubbed",
        "CHINESE" to "/language/chinese",
        "DUAL AUDIO" to "/language/dual-audio",
        "ENGLISH" to "/language/english",
        "FRENCH" to "/language/french",
        "GERMAN" to "/language/german",
        "GUJRATI" to "/language/gujrati",
        "HINDI" to "/language/hindi",
        "HINDI DUBBED" to "/language/hindi-dubbed",
        "INDONESIAN" to "/language/indonesian",
        "ITALIAN" to "/language/italian",
        "JAPANESE" to "/language/japanese",
        "KANNADA" to "/language/kannada",
        "KOREAN" to "/language/korean",
        "MALAYALAM" to "/language/malayalam",
        "MALAYSIAN" to "/language/malaysian",
        "MARATHI" to "/language/marathi",
        "OTHERS" to "/language/others",
        "PORTUGUESE" to "/language/portuguese",
        "PUNJABI" to "/language/punjabi",
        "SPANISH" to "/language/spanish",
        "TAMIL" to "/language/tamil",
        "TELUGU" to "/language/telugu",
        "TURKISH" to "/language/turkish",
        "VIETNAMESE" to "/language/vietnamese"
    )

    private val handlerUpdateDelay = 1500L

    private val ottLogoCache =
        ConcurrentHashMap<String, android.graphics.Bitmap>()

    // ---------------------------------------------------------
    // ON CREATE
    // ---------------------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_main)

        initializeViews()
        setupHeroSlider()
        setupHomeSections()
        setupBottomNavigationInsets()
        setupChannelList()
        setupSearch()
        setupPlayer()
        setupPlayerControls()
        setupFullscreenButton()
        setupBottomMenu()
        setupSocialLinks()

        showHomePage()

        loadChannelsFromJson()
        loadOttPlatforms()

        mainScrollView.post {
            updateRecyclerHeight()
        }

        if (!isAndroidTV) {
            handler.postDelayed({
                if (!isFinishing && !isDestroyed) {
                    checkForUpdateAutomatically()
                }
            }, handlerUpdateDelay)
        }
    }

    // ---------------------------------------------------------
    // INITIALIZE VIEWS
    // ---------------------------------------------------------

    private fun initializeViews() {
        mainScrollView = findViewById(R.id.main_scroll_view)
        headerLayout = findViewById(R.id.header_layout)
        bottomNavigation = findViewById(R.id.bottom_navigation)

        homePage = findViewById(R.id.home_page)
        liveTvPage = findViewById(R.id.live_tv_page)
        exploreLiveButton = findViewById(R.id.explore_live_button)

        exploreContainer = findViewById(R.id.explore_container)
        ottContainer = findViewById(R.id.ott_container)
        recentContainer = findViewById(R.id.recent_container)
        genresContainer = findViewById(R.id.genres_container)
        languagesContainer = findViewById(R.id.languages_container)

        playerView = findViewById(R.id.player_view)
        playerContainer = findViewById(R.id.player_container)
        currentChannelPanel = findViewById(R.id.current_channel_panel)
        currentChannelName = findViewById(R.id.current_channel_name)
        channelTitle = findViewById(R.id.channel_title)
        channelRecycler = findViewById(R.id.channel_recycler)

        searchButton = findViewById(R.id.search_button)
        searchBox = findViewById(R.id.search_box)
        fullscreenButton = findViewById(R.id.fullscreen_button)

        footerLayout = findViewById(R.id.footer_layout)
        footerFacebook = findViewById(R.id.footer_facebook)
        footerYoutube = findViewById(R.id.footer_youtube)
        footerInstagram = findViewById(R.id.footer_instagram)
        footerTiktok = findViewById(R.id.footer_tiktok)

        playerControls = findViewById(R.id.player_controls)
        playPauseButton = findViewById(R.id.play_pause_button)
        rewindButton = findViewById(R.id.rewind_button)
        forwardButton = findViewById(R.id.forward_button)
        liveText = findViewById(R.id.live_text)
    }

    // ---------------------------------------------------------
    // HOME PAGE
    // ---------------------------------------------------------

    private fun setupHomeSections() {
        buildCardRows(exploreContainer, exploreUrls, 2)
        ottContainer.removeAllViews()
        buildCardRows(recentContainer, recentUrls, 2)
        buildChipRows(genresContainer, genreUrls)
        buildChipRows(languagesContainer, languageUrls)
    }

    // ---------------------------------------------------------
    // HERO SLIDER - 6 EDITABLE ITEMS
    // ---------------------------------------------------------

    private fun setupHeroSlider() {
        val home = homePage as? LinearLayout ?: return
        if (home.childCount == 0) return

        // XML-এর পুরোনো static hero section সরিয়ে dynamic slider বসানো হবে।
        home.removeViewAt(0)

        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(4))
        }

        val flipper = ViewFlipper(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(430)
            )
            flipInterval = 5000
            isAutoStart = false
        }

        heroSlides.forEachIndexed { index, slide ->
            val slideView = createHeroSlide(slide, index)
            flipper.addView(slideView, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ))
        }

        val dots = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(8))
        }
        heroFlipper = flipper
        heroDots = dots
        updateHeroDots()

        wrapper.addView(flipper)
        wrapper.addView(dots)
        home.addView(wrapper, 0)

        var downX = 0f
        flipper.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { downX = event.x; true }
                MotionEvent.ACTION_UP -> {
                    val delta = event.x - downX
                    if (kotlin.math.abs(delta) > dp(45)) {
                        if (delta < 0) flipper.showNext() else flipper.showPrevious()
                        heroSlideIndex = flipper.displayedChild
                        updateHeroDots()
                    }
                    true
                }
                else -> true
            }
        }
        handler.removeCallbacks(heroSlideRunnable)
        handler.postDelayed(heroSlideRunnable, 5000L)
    }

    private fun createHeroSlide(slide: HeroSlide, index: Int): View {
        val frame = FrameLayout(this).apply {
            background = roundedBackground(Color.rgb(25, 31, 43), dp(18).toFloat())
            clipToOutline = true
        }

        val poster = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.rgb(38 + index * 2, 43, 55))
            contentDescription = slide.title
        }
        frame.addView(poster, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))
        if (slide.imageUrl.isNotBlank()) loadHeroImage(slide.imageUrl, poster)

        val shade = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.TRANSPARENT, 0xDD000000.toInt())
            )
        }
        frame.addView(shade, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
            setPadding(dp(22), dp(18), dp(22), dp(24))
        }
        val meta = TextView(this).apply {
            text = "${slide.category}   •   ${slide.year}   •   ${slide.duration}"
            textSize = 14f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }
        val title = TextView(this).apply {
            text = slide.title
            textSize = 29f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 2
            setPadding(0, dp(8), 0, dp(18))
        }
        val watch = TextView(this).apply {
            text = "▶   Watch Free"
            gravity = Gravity.CENTER
            textSize = 20f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(0x33000000)
                setStroke(dp(2), Color.WHITE)
                cornerRadius = dp(50).toFloat()
            }
            setPadding(dp(18), dp(15), dp(18), dp(15))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                if (slide.category.equals("Live TV", true)) showLiveTvPage()
                else openOttInApp(slide.url, slide.title)
            }
        }
        content.addView(meta)
        content.addView(title)
        content.addView(watch, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(66)
        ))
        frame.addView(content, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))
        return frame
    }

    private fun loadHeroImage(imageUrl: String, imageView: ImageView) {
        Thread {
            var connection: HttpURLConnection? = null
            try {
                connection = URL(imageUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = 10000
                connection.readTimeout = 10000
                val bitmap = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                if (bitmap != null) runOnUiThread {
                    if (!isFinishing && !isDestroyed) imageView.setImageBitmap(bitmap)
                }
            } catch (_: Exception) {
            } finally { connection?.disconnect() }
        }.start()
    }

    private fun updateHeroDots() {
        val dots = heroDots ?: return
        dots.removeAllViews()
        heroSlides.indices.forEach { index ->
            val dot = TextView(this).apply {
                text = if (index == heroSlideIndex) "●" else "•"
                textSize = if (index == heroSlideIndex) 17f else 15f
                setTextColor(if (index == heroSlideIndex) Color.WHITE else 0xFF9299A8.toInt())
                setPadding(dp(5), 0, dp(5), 0)
            }
            dots.addView(dot)
        }
    }

    // ---------------------------------------------------------
    // NORMAL CARD ROWS
    // ---------------------------------------------------------

    private fun buildCardRows(
        container: LinearLayout,
        items: Map<String, String>,
        columns: Int
    ) {
        container.removeAllViews()

        items.entries.toList().chunked(columns).forEach { rowItems ->

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }

            rowItems.forEach { item ->

                val card = TextView(this).apply {
                    text = item.key
                    gravity = Gravity.CENTER
                    textSize = 15f
                    setTextColor(Color.WHITE)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(8), dp(17), dp(8), dp(17))

                    background = roundedBackground(
                        Color.rgb(25, 39, 61),
                        dp(10).toFloat()
                    )

                    isClickable = true
                    isFocusable = true
                    isFocusableInTouchMode = !isAndroidTV
                    contentDescription = item.key

                    setOnClickListener {
                        if (item.key.equals("Live TV", true)) {
                            showLiveTvPage()
                        } else {
                            openConfiguredUrl(item.value, item.key)
                        }
                    }
                }

                val params = LinearLayout.LayoutParams(
                    0,
                    dp(74),
                    1f
                ).apply {
                    setMargins(dp(5), dp(5), dp(5), dp(5))
                }

                row.addView(card, params)
            }

            if (rowItems.size < columns) {
                repeat(columns - rowItems.size) {
                    row.addView(
                        View(this),
                        LinearLayout.LayoutParams(0, dp(74), 1f)
                    )
                }
            }

            container.addView(row)
        }
    }

    // ---------------------------------------------------------
    // OTT JSON LOADER
    // ---------------------------------------------------------

    private fun loadOttPlatforms() {
        Thread {
            var connection: HttpURLConnection? = null

            try {
                connection =
                    URL(ottJsonUrl).openConnection() as HttpURLConnection

                connection.requestMethod = "GET"
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                connection.useCaches = false
                connection.setRequestProperty(
                    "User-Agent",
                    "ROYALCYBER-TV-Android"
                )

                val responseCode = connection.responseCode

                if (responseCode !in 200..299) {
                    throw Exception("HTTP $responseCode")
                }

                val jsonText = connection.inputStream
                    .bufferedReader()
                    .use { it.readText() }

                val jsonArray = JSONArray(jsonText)
                val platforms = mutableListOf<OttPlatform>()

                for (i in 0 until jsonArray.length()) {
                    val item = jsonArray.optJSONObject(i) ?: continue

                    val name = item.optString("name").trim()
                    val logo = item.optString("logo").trim()
                    val url = item.optString("url").trim()

                    if (name.isNotBlank()) {
                        platforms.add(
                            OttPlatform(
                                name = name,
                                logo = logo,
                                url = url
                            )
                        )
                    }
                }

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    ottPlatforms = platforms
                    buildOttPlatformRows(platforms)
                }

            } catch (_: Exception) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        ottContainer.removeAllViews()

                        val message = TextView(this).apply {
                            text = "OTT Platform লোড করা যাচ্ছে না"
                            textSize = 13f
                            setTextColor(Color.LTGRAY)
                            gravity = Gravity.CENTER
                            setPadding(
                                dp(12),
                                dp(18),
                                dp(12),
                                dp(18)
                            )
                        }

                        ottContainer.addView(message)
                    }
                }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

    // ---------------------------------------------------------
    // BUILD OTT CARDS
    // ---------------------------------------------------------

    private fun buildOttPlatformRows(
        platforms: List<OttPlatform>
    ) {
        ottContainer.removeAllViews()
        if (platforms.isEmpty()) {
            val emptyText = TextView(this).apply {
                text = "কোনো OTT Platform পাওয়া যায়নি"
                setTextColor(Color.LTGRAY)
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(15), dp(10), dp(15))
            }
            ottContainer.addView(emptyText)
            return
        }

        val horizontalScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            setPadding(dp(10), dp(4), dp(10), dp(8))
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        platforms.forEach { platform ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(9), dp(12), dp(9), dp(10))
                background = roundedBackground(Color.rgb(25, 39, 61), dp(16).toFloat())
                isClickable = true
                isFocusable = true
                isFocusableInTouchMode = !isAndroidTV
                contentDescription = platform.name
                setOnClickListener { openOttInApp(platform.url, platform.name) }
            }
            val logoView = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = roundedBackground(Color.rgb(12, 16, 24), dp(60).toFloat())
                clipToOutline = true
                contentDescription = "${platform.name} logo"
            }
            card.addView(logoView, LinearLayout.LayoutParams(dp(68), dp(68)))
            val nameView = TextView(this).apply {
                text = platform.name
                gravity = Gravity.CENTER
                textSize = 13f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 2
                setPadding(0, dp(7), 0, 0)
            }
            card.addView(nameView, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(38)
            ))
            row.addView(card, LinearLayout.LayoutParams(dp(112), dp(132)).apply {
                setMargins(dp(5), dp(3), dp(5), dp(3))
            })
            if (platform.logo.isNotBlank()) loadOttLogo(platform.logo, logoView)
        }
        horizontalScroll.addView(row)
        ottContainer.addView(horizontalScroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
    }

    // ---------------------------------------------------------
    // OTT IN-APP WEBVIEW
    // ---------------------------------------------------------

    @SuppressLint("SetJavaScriptEnabled")
    private fun openOttInApp(
        url: String,
        title: String
    ) {
        if (url.isBlank()) {
            Toast.makeText(
                this,
                "$title URL এখনো সেট করা হয়নি",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val uri = try {
            Uri.parse(url)
        } catch (_: Exception) {
            null
        }

        if (
            uri == null ||
            (uri.scheme != "https" && uri.scheme != "http") ||
            uri.host.isNullOrBlank()
        ) {
            Toast.makeText(
                this,
                "সঠিক OTT URL দেওয়া হয়নি",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        // আগে অন্য WebView থাকলে বন্ধ করবে
        closeOttWebView()

        // OTT চালু করার সময় Live TV Player pause
        try {
            player?.pause()
        } catch (_: Exception) {
        }

        val root = findViewById<ViewGroup>(android.R.id.content)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)

            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )

            isFocusable = true
            isFocusableInTouchMode = true
        }

        // OTT Toolbar
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(12), 0)
            setBackgroundColor(Color.rgb(15, 25, 40))
        }

        // Back Button
        val backButton = TextView(this).apply {
            text = "‹"
            textSize = 36f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT
            setPadding(dp(8), 0, dp(8), dp(5))

            isClickable = true
            isFocusable = true

            setOnClickListener {
                handleOttBack()
            }
        }

        toolbar.addView(
            backButton,
            LinearLayout.LayoutParams(
                dp(52),
                dp(52)
            )
        )

        // OTT Title
        val titleView = TextView(this).apply {
            text = title
            textSize = 16f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            gravity = Gravity.CENTER_VERTICAL
        }

        toolbar.addView(
            titleView,
            LinearLayout.LayoutParams(
                0,
                dp(52),
                1f
            )
        )

        // WebView
        val webView = WebView(this)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = true
            javaScriptCanOpenWindowsAutomatically = true
            mediaPlaybackRequiresUserGesture = false
            setSupportMultipleWindows(false)
            builtInZoomControls = false
            displayZoomControls = false
            loadWithOverviewMode = true
            useWideViewPort = true
        }

        webView.setBackgroundColor(Color.BLACK)

        webView.webViewClient = object : WebViewClient() {

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {

                val scheme = request.url.scheme?.lowercase()

                // HTTP/HTTPS লিংক অ্যাপের WebView-তেই খুলবে
                return when (scheme) {
                    "http", "https" -> false
                    else -> true
                }
            }
        }

        webView.webChromeClient = WebChromeClient()

        // Toolbar এবং WebView যোগ করা
        container.addView(
            toolbar,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(52)
            )
        )

        container.addView(
            webView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        // Main Activity-র উপরে OTT পেজ দেখানো
        root.addView(container)

        ottWebView = webView
        ottWebContainer = container

        // OTT URL load
        webView.loadUrl(uri.toString())

        // Android TV-তে WebView focus
        if (isAndroidTV) {
            webView.requestFocus()
        }
    }

    // ---------------------------------------------------------
    // OTT BACK HANDLER
    // ---------------------------------------------------------

    private fun handleOttBack() {
        val webView = ottWebView

        if (webView == null) {
            closeOttWebView()
            return
        }

        try {
            if (webView.canGoBack()) {
                webView.goBack()
            } else {
                closeOttWebView()
            }
        } catch (_: Exception) {
            closeOttWebView()
        }
    }

    // ---------------------------------------------------------
    // CLOSE OTT WEBVIEW
    // ---------------------------------------------------------

    private fun closeOttWebView() {

        val webView = ottWebView
        val container = ottWebContainer

        ottWebView = null
        ottWebContainer = null

        try {
            webView?.stopLoading()
            webView?.loadUrl("about:blank")
            webView?.clearHistory()
            webView?.removeAllViews()
            webView?.destroy()
        } catch (_: Exception) {
        }

        try {
            container?.let {
                (it.parent as? ViewGroup)?.removeView(it)
            }
        } catch (_: Exception) {
        }
    }

    // ---------------------------------------------------------
    // LOAD OTT LOGO
    // ---------------------------------------------------------

    private fun loadOttLogo(
        imageUrl: String,
        imageView: ImageView
    ) {
        val cached = ottLogoCache[imageUrl]

        if (cached != null) {
            imageView.setImageBitmap(cached)
            return
        }

        Thread {
            var connection: HttpURLConnection? = null

            try {
                connection =
                    URL(imageUrl).openConnection() as HttpURLConnection

                connection.connectTimeout = 10000
                connection.readTimeout = 10000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0"
                )

                if (connection.responseCode !in 200..299) {
                    throw Exception("Logo HTTP error")
                }

                val bitmap = connection.inputStream.use {
                    BitmapFactory.decodeStream(it)
                }

                if (bitmap != null) {
                    ottLogoCache[imageUrl] = bitmap

                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) {
                            imageView.setImageBitmap(bitmap)
                        }
                    }
                }

            } catch (_: Exception) {
                // Logo না পাওয়া গেলে শুধু নাম দেখাবে।
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

    // ---------------------------------------------------------
    // CHIP ROWS
    // ---------------------------------------------------------

    private fun buildChipRows(
        container: LinearLayout,
        items: Map<String, String>
    ) {
        container.removeAllViews()

        items.entries.toList().chunked(2).forEach { rowItems ->

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }

            rowItems.forEach { item ->

                val chip = TextView(this).apply {
                    text = item.key
                    gravity = Gravity.CENTER
                    textSize = 12f
                    setTextColor(Color.WHITE)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(5), dp(12), dp(5), dp(12))

                    background = roundedBackground(
                        Color.rgb(29, 39, 55),
                        dp(7).toFloat()
                    )

                    isClickable = true
                    isFocusable = true
                    isFocusableInTouchMode = !isAndroidTV

                    setOnClickListener {
                        openConfiguredUrl(
                            baseMovieSite + item.value,
                            item.key
                        )
                    }
                }

                val params = LinearLayout.LayoutParams(
                    0,
                    dp(43),
                    1f
                ).apply {
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                }

                row.addView(chip, params)
            }

            if (rowItems.size < 2) {
                row.addView(
                    View(this),
                    LinearLayout.LayoutParams(0, dp(43), 1f)
                )
            }

            container.addView(row)
        }
    }

    // ---------------------------------------------------------
    // COMMON HELPERS
    // ---------------------------------------------------------

    private fun roundedBackground(
        color: Int,
        radius: Float
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun openConfiguredUrl(
        url: String,
        title: String
    ) {
        if (url.isBlank()) {
            Toast.makeText(
                this,
                "$title URL এখনো সেট করা হয়নি",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        openUrl(url)
    }

    // ---------------------------------------------------------
    // PAGE NAVIGATION
    // ---------------------------------------------------------

    private fun showHomePage() {
        if (isFullscreen) {
            exitFullscreen()
        }

        homePage.visibility = View.VISIBLE
        liveTvPage.visibility = View.GONE

        searchBox.visibility = View.GONE
        searchBox.text.clear()

        mainScrollView.scrollTo(0, 0)

        if (isAndroidTV) {
            homePage.isFocusable = true
            homePage.requestFocus()
        }
    }

    private fun showLiveTvPage() {
        if (isFullscreen) {
            exitFullscreen()
        }

        homePage.visibility = View.GONE
        liveTvPage.visibility = View.VISIBLE

        searchBox.visibility = View.GONE
        searchBox.text.clear()

        channelAdapter.updateList(channels)

        channelRecycler.post {
            updateRecyclerHeight()

            if (isAndroidTV) {
                channelRecycler.requestFocus()
            }
        }

        mainScrollView.scrollTo(0, 0)
    }

    // ---------------------------------------------------------
    // ONLINE CHANNEL JSON
    // ---------------------------------------------------------

    private fun loadChannelsFromJson() {
        Thread {
            var connection: HttpURLConnection? = null

            try {
                connection =
                    URL(channelsJsonUrl).openConnection() as HttpURLConnection

                connection.requestMethod = "GET"
                connection.connectTimeout = 10000
                connection.readTimeout = 10000
                connection.useCaches = false

                val responseCode = connection.responseCode

                if (responseCode !in 200..299) {
                    throw Exception("HTTP $responseCode")
                }

                val jsonText = connection.inputStream
                    .bufferedReader()
                    .use { it.readText() }

                val jsonArray = JSONArray(jsonText)
                val loadedChannels = mutableListOf<Channel>()

                for (index in 0 until jsonArray.length()) {
                    val item = jsonArray.optJSONObject(index) ?: continue

                    val name = item.optString("name").trim()
                    val logo = item.optString("logo").trim()
                    val streamUrl = item.optString("streamUrl").trim()

                    if (name.isNotEmpty() && streamUrl.isNotEmpty()) {
                        loadedChannels.add(
                            Channel(
                                name = name,
                                logo = logo,
                                streamUrl = streamUrl
                            )
                        )
                    }
                }

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread

                    channels = loadedChannels
                    channelAdapter.updateList(channels)

                    channelRecycler.post {
                        updateRecyclerHeight()
                    }

                    syncNewChannelNotifications()

                    if (channels.isNotEmpty() && currentChannel == null) {
                        playChannel(channels[0], false)
                    }
                }

            } catch (_: Exception) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(
                            this,
                            "অনলাইন channels.json লোড করা যাচ্ছে না",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

    // ---------------------------------------------------------
    // CHANNEL NOTIFICATIONS
    // ---------------------------------------------------------

    private fun syncNewChannelNotifications() {
        try {
            val prefs = getSharedPreferences(
                notificationPrefsName,
                MODE_PRIVATE
            )

            val currentNames = channels
                .map { it.name.trim() }
                .filter { it.isNotEmpty() }
                .toSet()

            val savedKnown = prefs.getStringSet(
                knownChannelsKey,
                null
            )

            if (savedKnown == null) {
                prefs.edit()
                    .putStringSet(knownChannelsKey, currentNames)
                    .putString(
                        pendingNotificationsKey,
                        JSONArray().toString()
                    )
                    .apply()
                return
            }

            val known = savedKnown.toMutableSet()
            val pending = getPendingNotifications()

            currentNames
                .filter { !known.contains(it) }
                .forEach { newName ->
                    if (!pending.contains(newName)) {
                        pending.add(newName)
                    }
                }

            known.addAll(currentNames)

            prefs.edit()
                .putStringSet(knownChannelsKey, known)
                .apply()

            savePendingNotifications(pending)

        } catch (_: Exception) {
        }
    }

    private fun getPendingNotifications(): MutableList<String> {
        val result = mutableListOf<String>()

        try {
            val raw = getSharedPreferences(
                notificationPrefsName,
                MODE_PRIVATE
            ).getString(pendingNotificationsKey, null)

            if (raw.isNullOrBlank()) return result

            val json = JSONArray(raw)

            for (index in 0 until json.length()) {
                val name = json.optString(index).trim()

                if (name.isNotEmpty() && !result.contains(name)) {
                    result.add(name)
                }
            }
        } catch (_: Exception) {
        }

        return result
    }

    private fun savePendingNotifications(
        notifications: List<String>
    ) {
        try {
            val json = JSONArray()

            notifications.forEach {
                if (it.isNotBlank()) {
                    json.put(it.trim())
                }
            }

            getSharedPreferences(
                notificationPrefsName,
                MODE_PRIVATE
            ).edit()
                .putString(pendingNotificationsKey, json.toString())
                .apply()

        } catch (_: Exception) {
        }
    }

    private fun showNotificationDialog() {
        if (isFinishing || isDestroyed) return

        val pending = getPendingNotifications()

        if (pending.isEmpty()) {
            Toast.makeText(
                this,
                "কোনো নতুন Notification নেই",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val items = pending.map {
            "🔴  নতুন Channel যুক্ত হয়েছে\n$it"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Notification")
            .setItems(items) { dialog, which ->

                if (which !in pending.indices) {
                    return@setItems
                }

                val channelName = pending[which]
                val remaining = pending.toMutableList()

                remaining.removeAt(which)
                savePendingNotifications(remaining)

                dialog.dismiss()

                val channel = channels.firstOrNull {
                    it.name.trim().equals(
                        channelName.trim(),
                        ignoreCase = true
                    )
                }

                if (channel == null) {
                    Toast.makeText(
                        this,
                        "Channel পাওয়া যায়নি",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setItems
                }

                openChannelFromNotification(channel)
            }
            .setNegativeButton("বন্ধ করুন", null)
            .show()
    }

    private fun openChannelFromNotification(channel: Channel) {
        if (isFinishing || isDestroyed) return

        showLiveTvPage()

        searchBox.visibility = View.GONE
        searchBox.text.clear()

        channelAdapter.updateList(channels)
        playChannel(channel, false)

        channelRecycler.post {
            val index = channels.indexOfFirst {
                it.name.trim().equals(
                    channel.name.trim(),
                    ignoreCase = true
                )
            }

            if (index < 0) return@post

            channelRecycler.scrollToPosition(index)

            channelRecycler.post {
                val holder =
                    channelRecycler.findViewHolderForAdapterPosition(index)

                val itemTop = holder?.itemView?.top ?: 0

                mainScrollView.smoothScrollTo(
                    0,
                    channelRecycler.top + itemTop
                )

                if (isAndroidTV) {
                    holder?.itemView?.requestFocus()
                }
            }
        }
    }

    // ---------------------------------------------------------
    // BOTTOM NAVIGATION INSETS
    // ---------------------------------------------------------

    private fun setupBottomNavigationInsets() {
        val density = resources.displayMetrics.density
        bottomNavigationBaseHeight = (76f * density).toInt()

        ViewCompat.setOnApplyWindowInsetsListener(
            bottomNavigation
        ) { view, insets ->

            val navInsets = insets.getInsets(
                WindowInsetsCompat.Type.navigationBars()
            )

            val params = view.layoutParams
            params.height = bottomNavigationBaseHeight + navInsets.bottom
            view.layoutParams = params

            view.setPadding(
                view.paddingLeft,
                0,
                view.paddingRight,
                navInsets.bottom
            )

            insets
        }

        ViewCompat.requestApplyInsets(bottomNavigation)
    }

    // ---------------------------------------------------------
    // CHANNEL LIST
    // ---------------------------------------------------------

    private fun setupChannelList() {
        val columns = if (isAndroidTV) 5 else 3

        channelRecycler.layoutManager =
            GridLayoutManager(this, columns)

        channelAdapter = ChannelAdapter(
            channels = channels,
            onChannelClick = { channel ->
                playChannel(channel)
            }
        )

        channelRecycler.adapter = channelAdapter
        channelRecycler.isNestedScrollingEnabled = false
        channelRecycler.setHasFixedSize(false)

        channelRecycler.isFocusable = isAndroidTV
        channelRecycler.isFocusableInTouchMode = isAndroidTV

        updateRecyclerHeight()
    }

    private fun updateRecyclerHeight() {
        if (!::channelAdapter.isInitialized) return

        val itemCount = channelAdapter.itemCount
        val columns = if (isAndroidTV) 5 else 3

        val rows = if (itemCount == 0) {
            0
        } else {
            (itemCount + columns - 1) / columns
        }

        val heightPx = dp(rows * 145 + 15)

        val params = channelRecycler.layoutParams
        params.height = heightPx
        channelRecycler.layoutParams = params
    }

    // ---------------------------------------------------------
    // PLAYER SETUP
    // ---------------------------------------------------------

    private fun setupPlayer() {
        try {
            player = ExoPlayer.Builder(this).build()

            playerView.player = player
            playerView.useController = false
            playerView.keepScreenOn = true

            playerView.setShowBuffering(
                PlayerView.SHOW_BUFFERING_WHEN_PLAYING
            )

            player?.repeatMode = Player.REPEAT_MODE_ONE

            player?.addListener(
                object : Player.Listener {

                    override fun onIsPlayingChanged(
                        isPlaying: Boolean
                    ) {
                        if (!isFinishing && !isDestroyed) {
                            updatePlayPauseButton(isPlaying)
                        }
                    }

                    override fun onPlaybackStateChanged(
                        playbackState: Int
                    ) {
                        if (isFinishing || isDestroyed) return

                        when (playbackState) {
                            Player.STATE_BUFFERING -> {
                                liveText.text = "●  BUFFERING..."
                            }

                            Player.STATE_READY -> {
                                liveText.text = "●  LIVE"
                            }

                            Player.STATE_ENDED -> {
                                liveText.text = "●  LIVE"
                            }

                            Player.STATE_IDLE -> Unit
                        }
                    }

                    override fun onPlayerError(
                        error: PlaybackException
                    ) {
                        if (isFinishing || isDestroyed) return

                        liveText.text = "●  ERROR"
                        updatePlayPauseButton(false)

                        Toast.makeText(
                            this@MainActivity,
                            "এই Channel চালু করা যাচ্ছে না",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            )

        } catch (_: Exception) {
            player = null

            Toast.makeText(
                this,
                "Player চালু করা যাচ্ছে না",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // ---------------------------------------------------------
    // PLAYER CONTROLS
    // ---------------------------------------------------------

    private fun setupPlayerControls() {

        playPauseButton.setOnClickListener {
            val exoPlayer = player ?: return@setOnClickListener

            try {
                when {
                    exoPlayer.playbackState == Player.STATE_IDLE ||
                        exoPlayer.playbackState == Player.STATE_ENDED -> {
                        resumePlayback()
                    }

                    exoPlayer.isPlaying -> exoPlayer.pause()

                    else -> exoPlayer.play()
                }

                updatePlayPauseButton(exoPlayer.isPlaying)
                showControlsTemporarily()

            } catch (_: Exception) {
            }
        }

        rewindButton.setOnClickListener {
            try {
                player?.seekBack()
            } catch (_: Exception) {
            }

            showControlsTemporarily()
        }

        forwardButton.setOnClickListener {
            try {
                player?.seekForward()
            } catch (_: Exception) {
            }

            showControlsTemporarily()
        }

        playerView.setOnClickListener {
            if (playerControls.visibility == View.VISIBLE) {
                playerControls.visibility = View.GONE
                handler.removeCallbacks(hideControlsRunnable)
            } else {
                playerControls.visibility = View.VISIBLE
                showControlsTemporarily()
            }
        }

        updatePlayPauseButton(false)
    }

    private fun updatePlayPauseButton(isPlaying: Boolean) {
        playPauseButton.text = if (isPlaying) "❚❚" else "▶"
    }

    private fun showControlsTemporarily() {
        handler.removeCallbacks(hideControlsRunnable)

        if (!isFullscreen) {
            handler.postDelayed(
                hideControlsRunnable,
                5000
            )
        }
    }

    // ---------------------------------------------------------
    // PLAY CHANNEL
    // ---------------------------------------------------------

    private fun playChannel(
        channel: Channel,
        scrollHomeToTop: Boolean = true
    ) {
        if (isFinishing || isDestroyed) return

        val url = channel.streamUrl.trim()

        if (url.isEmpty()) {
            Toast.makeText(
                this,
                "Stream URL পাওয়া যায়নি",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val exoPlayer = player

        if (exoPlayer == null) {
            Toast.makeText(
                this,
                "Player প্রস্তুত নয়",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        currentChannel = channel

        try {
            val dataSourceFactory =
                DefaultHttpDataSource.Factory()
                    .setAllowCrossProtocolRedirects(true)

            val mediaSource =
                HlsMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(url))

            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            exoPlayer.setMediaSource(mediaSource)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
            exoPlayer.play()

            currentChannelName.text = channel.name
            liveText.text = "●  BUFFERING..."
            playerControls.visibility = View.VISIBLE

            updatePlayPauseButton(true)
            showControlsTemporarily()

            if (scrollHomeToTop && !isFullscreen) {
                mainScrollView.post {
                    if (!isFinishing && !isDestroyed) {
                        mainScrollView.smoothScrollTo(0, 0)
                    }
                }
            }

        } catch (_: Exception) {
            liveText.text = "●  ERROR"
            updatePlayPauseButton(false)

            Toast.makeText(
                this,
                "এই Channel চালু করা যাচ্ছে না",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun resumePlayback() {
        if (isFinishing || isDestroyed) return

        val exoPlayer = player ?: return

        try {
            if (
                exoPlayer.playbackState == Player.STATE_IDLE ||
                exoPlayer.playbackState == Player.STATE_ENDED
            ) {
                currentChannel?.let {
                    playChannel(it, false)
                    return
                }
            }

            exoPlayer.playWhenReady = true
            exoPlayer.play()
            updatePlayPauseButton(true)

        } catch (_: Exception) {
        }
    }

    // ---------------------------------------------------------
    // SEARCH
    // ---------------------------------------------------------

    private fun setupSearch() {
        val parent = searchBox.parent as? ViewGroup
        if (parent != null && searchResultsContainer == null) {
            val results = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(4), dp(12), dp(8))
                visibility = View.GONE
            }
            val index = parent.indexOfChild(searchBox)
            parent.addView(results, (index + 1).coerceAtMost(parent.childCount))
            searchResultsContainer = results
        }

        searchBox.hint = "Search movies, series, channels, OTT..."
        searchButton.setOnClickListener {
            if (searchBox.visibility == View.GONE) {
                searchBox.visibility = View.VISIBLE
                searchBox.requestFocus()
            } else {
                searchBox.text.clear()
                searchBox.visibility = View.GONE
                searchResultsContainer?.visibility = View.GONE
                if (isAndroidTV && liveTvPage.visibility == View.VISIBLE) channelRecycler.requestFocus()
            }
        }

        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s?.toString()?.trim().orEmpty()
                updateGlobalSearchResults(query)
                val filteredChannels = if (query.isBlank()) channels else channels.filter {
                    it.name.contains(query, ignoreCase = true)
                }
                if (::channelAdapter.isInitialized) {
                    channelAdapter.updateList(filteredChannels)
                    channelRecycler.post { updateRecyclerHeight() }
                }
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }

    private fun updateGlobalSearchResults(query: String) {
        val container = searchResultsContainer ?: return
        container.removeAllViews()
        if (query.isBlank()) {
            container.visibility = View.GONE
            return
        }
        container.visibility = View.VISIBLE

        val matches = mutableListOf<Triple<String, String, () -> Unit>>()
        channels.filter { it.name.contains(query, true) }.forEach { channel ->
            matches.add(Triple(channel.name, "Live TV Channel") {
                showLiveTvPage()
                playChannel(channel, false)
            })
        }
        ottPlatforms.filter { it.name.contains(query, true) }.forEach { platform ->
            matches.add(Triple(platform.name, "OTT Platform") {
                openOttInApp(platform.url, platform.name)
            })
        }
        heroSlides.filter { it.title.contains(query, true) || it.category.contains(query, true) }.forEach { slide ->
            matches.add(Triple(slide.title, "${slide.category} • Featured") {
                if (slide.category.equals("Live TV", true)) showLiveTvPage()
                else openOttInApp(slide.url, slide.title)
            })
        }
        (exploreUrls.keys + recentUrls.keys + genreUrls.keys + languageUrls.keys)
            .distinct().filter { it.contains(query, true) }
            .forEach { name ->
                val url = exploreUrls[name] ?: recentUrls[name]
                ?: genreUrls[name]?.let { baseMovieSite + it }
                ?: languageUrls[name]?.let { baseMovieSite + it }
                ?: ""
                matches.add(Triple(name, "Content Category") {
                    if (name.equals("Live TV", true)) showLiveTvPage()
                    else openConfiguredUrl(url, name)
                })
            }

        if (matches.isEmpty()) {
            val empty = TextView(this).apply {
                text = "কোনো কনটেন্ট পাওয়া যায়নি"
                setTextColor(Color.LTGRAY)
                textSize = 14f
                setPadding(dp(12), dp(14), dp(12), dp(14))
            }
            container.addView(empty)
            return
        }
        matches.distinctBy { it.first }.take(30).forEach { match ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = roundedBackground(Color.rgb(25, 39, 61), dp(9).toFloat())
                isClickable = true
                isFocusable = true
                setOnClickListener { match.third.invoke() }
            }
            val title = TextView(this).apply {
                text = match.first
                setTextColor(Color.WHITE)
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
            }
            val type = TextView(this).apply {
                text = match.second
                setTextColor(0xFF9EABC0.toInt())
                textSize = 11f
            }
            item.addView(title)
            item.addView(type)
            container.addView(item, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(3), 0, dp(3)) })
        }
    }

    // ---------------------------------------------------------
    // FULLSCREEN
    // ---------------------------------------------------------

    private fun setupFullscreenButton() {
        fullscreenButton.setOnClickListener {
            if (isFullscreen) {
                exitFullscreen()
            } else {
                enterFullscreen()
            }
        }
    }

    private fun enterFullscreen() {
        if (isFullscreen) return

        if (liveTvPage.visibility != View.VISIBLE) {
            showLiveTvPage()
        }

        isFullscreen = true
        searchWasVisible = searchBox.visibility == View.VISIBLE

        searchBox.visibility = View.GONE

        mainScrollView.scrollTo(0, 0)
        mainScrollView.isVerticalScrollBarEnabled = false
        mainScrollView.overScrollMode = View.OVER_SCROLL_NEVER

        requestedOrientation =
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE

        headerLayout.visibility = View.GONE
        currentChannelPanel.visibility = View.GONE
        channelTitle.visibility = View.GONE
        channelRecycler.visibility = View.GONE
        footerLayout.visibility = View.GONE
        bottomNavigation.visibility = View.GONE

        hideSystemBars()

        playerControls.visibility = View.VISIBLE
        handler.removeCallbacks(hideControlsRunnable)

        window.decorView.post {
            if (isFullscreen) {
                applyFullscreenPlayerSize()
            }
        }

        window.decorView.postDelayed({
            if (isFullscreen) {
                applyFullscreenPlayerSize()
            }
        }, 250)
    }

    private fun applyFullscreenPlayerSize() {
        if (!isFullscreen) return

        val width = mainScrollView.width
        val height = mainScrollView.height

        if (width <= 0 || height <= 0) {
            window.decorView.post {
                if (isFullscreen) {
                    applyFullscreenPlayerSize()
                }
            }
            return
        }

        val params = playerContainer.layoutParams
        params.width = width
        params.height = height
        playerContainer.layoutParams = params

        mainScrollView.scrollTo(0, 0)
        playerContainer.requestLayout()
    }

    private fun exitFullscreen() {
        if (!isFullscreen) return

        isFullscreen = false
        handler.removeCallbacks(hideControlsRunnable)

        requestedOrientation =
            if (isAndroidTV) {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }

        showSystemBars()

        window.decorView.postDelayed({
            if (!isFullscreen) {
                restoreNormalLayout()
            }
        }, 250)
    }

    private fun restoreNormalLayout() {
        if (isFullscreen) return

        try {
            val params = playerContainer.layoutParams
            params.width = ViewGroup.LayoutParams.MATCH_PARENT
            params.height = dp(normalPlayerHeight)
            playerContainer.layoutParams = params

            headerLayout.visibility = View.VISIBLE
            bottomNavigation.visibility = View.VISIBLE

            if (liveTvPage.visibility == View.VISIBLE) {
                homePage.visibility = View.GONE
                liveTvPage.visibility = View.VISIBLE

                currentChannelPanel.visibility = View.VISIBLE
                channelTitle.visibility = View.VISIBLE
                channelRecycler.visibility = View.VISIBLE
            } else {
                homePage.visibility = View.VISIBLE
                liveTvPage.visibility = View.GONE
            }

            footerLayout.visibility = View.VISIBLE

            searchBox.visibility =
                if (
                    liveTvPage.visibility == View.VISIBLE &&
                    searchWasVisible
                ) {
                    View.VISIBLE
                } else {
                    View.GONE
                }

            mainScrollView.isVerticalScrollBarEnabled = true
            mainScrollView.overScrollMode = View.OVER_SCROLL_NEVER
            mainScrollView.scrollTo(0, 0)

            mainScrollView.post {
                if (!isFinishing && !isDestroyed) {
                    updateRecyclerHeight()
                    mainScrollView.scrollTo(0, 0)
                }
            }

            ViewCompat.requestApplyInsets(bottomNavigation)

            playerControls.visibility = View.VISIBLE
            showControlsTemporarily()
            playerContainer.requestLayout()

        } catch (_: Exception) {
        }
    }

    private fun hideSystemBars() {
        try {
            val controller = WindowCompat.getInsetsController(
                window,
                window.decorView
            )

            controller.hide(WindowInsetsCompat.Type.systemBars())

            controller.systemBarsBehavior =
                WindowInsetsControllerCompat
                    .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        } catch (_: Exception) {
        }
    }

    private fun showSystemBars() {
        try {
            val controller = WindowCompat.getInsetsController(
                window,
                window.decorView
            )

            controller.show(WindowInsetsCompat.Type.systemBars())
            ViewCompat.requestApplyInsets(bottomNavigation)

        } catch (_: Exception) {
        }
    }

    // ---------------------------------------------------------
    // CONFIGURATION CHANGE
    // ---------------------------------------------------------

    override fun onConfigurationChanged(
        newConfig: Configuration
    ) {
        super.onConfigurationChanged(newConfig)

        window.decorView.post {
            if (isFullscreen) {
                if (
                    newConfig.orientation ==
                    Configuration.ORIENTATION_LANDSCAPE
                ) {
                    hideSystemBars()
                    mainScrollView.isVerticalScrollBarEnabled = false
                    mainScrollView.overScrollMode = View.OVER_SCROLL_NEVER
                    mainScrollView.scrollTo(0, 0)
                    applyFullscreenPlayerSize()
                }
            } else {
                showSystemBars()
                restoreNormalLayout()
            }
        }
    }

    // ---------------------------------------------------------
    // BOTTOM MENU
    // ---------------------------------------------------------

    private fun setupBottomMenu() {

        findViewById<View>(R.id.menu_home).setOnClickListener {
            showHomePage()
        }

        findViewById<View>(R.id.menu_notification).setOnClickListener {
            showNotificationDialog()
        }

        findViewById<View>(R.id.menu_update).setOnClickListener {
            openUpdateScreen()
        }

        findViewById<View>(R.id.menu_channel).setOnClickListener {
            showLiveTvPage()
        }
    }

    // ---------------------------------------------------------
    // UPDATE
    // ---------------------------------------------------------

    private fun checkForUpdateAutomatically() {
        if (updateCheckStarted) return

        updateCheckStarted = true

        try {
            startActivity(
                Intent(this, UpdateActivity::class.java)
            )
        } catch (_: Exception) {
            updateCheckStarted = false
        }
    }

    private fun openUpdateScreen() {
        try {
            startActivity(
                Intent(this, UpdateActivity::class.java)
            )
        } catch (_: Exception) {
            Toast.makeText(
                this,
                "Update System চালু করা যাচ্ছে না",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // ---------------------------------------------------------
    // SOCIAL LINKS
    // ---------------------------------------------------------

    private fun setupSocialLinks() {

        footerFacebook.setOnClickListener {
            openUrl("https://www.facebook.com/royalcyber.7r")
        }

        footerYoutube.setOnClickListener {
            openUrl("https://www.youtube.com/@rhmultimedia5712")
        }

        footerInstagram.setOnClickListener {
            openUrl("https://www.instagram.com/crimeworld06266")
        }

        footerTiktok.setOnClickListener {
            Toast.makeText(
                this,
                "TikTok link এখনো সেট করা হয়নি",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // ---------------------------------------------------------
    // EXTERNAL URL
    // ---------------------------------------------------------

    private fun openUrl(url: String) {
        try {
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse(url)
            )

            startActivity(intent)

        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                this,
                "Link খোলা যাচ্ছে না",
                Toast.LENGTH_SHORT
            ).show()

        } catch (_: Exception) {
            Toast.makeText(
                this,
                "Link খোলা যাচ্ছে না",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // ---------------------------------------------------------
    // BACK BUTTON
    // ---------------------------------------------------------

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {

        when {
            // OTT WebView খোলা থাকলে আগে সেটি পরিচালনা করবে
            ottWebView != null -> {
                handleOttBack()
            }

            isFullscreen -> {
                exitFullscreen()
            }

            liveTvPage.visibility == View.VISIBLE -> {
                showHomePage()
            }

            else -> {
                super.onBackPressed()
            }
        }
    }

    // ---------------------------------------------------------
    // RESUME
    // ---------------------------------------------------------

    override fun onResume() {
        super.onResume()
        if (heroFlipper != null) handler.postDelayed(heroSlideRunnable, 5000L)
        ottWebView?.onResume()

        if (isFullscreen) {
            hideSystemBars()

            window.decorView.post {
                if (isFullscreen) {
                    applyFullscreenPlayerSize()
                }
            }
        } else {
            ViewCompat.requestApplyInsets(bottomNavigation)
        }

        // OTT খোলা থাকলে Live TV Player চালু করবে না
        if (ottWebView != null) {
            return
        }

        player?.let { exoPlayer ->
            when (exoPlayer.playbackState) {

                Player.STATE_IDLE,
                Player.STATE_ENDED -> {
                    if (currentChannel != null) {
                        resumePlayback()
                    }
                }

                Player.STATE_READY -> {
                    try {
                        exoPlayer.play()
                        updatePlayPauseButton(true)
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------
    // PAUSE
    // ---------------------------------------------------------

    override fun onPause() {
        handler.removeCallbacks(heroSlideRunnable)
        try {
            ottWebView?.onPause()
            player?.pause()
        } catch (_: Exception) {
        }

        super.onPause()
    }

    // ---------------------------------------------------------
    // DESTROY
    // ---------------------------------------------------------

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        heroFlipper = null
        heroDots = null

        // Activity বন্ধ হলে OTT WebView পরিষ্কার করবে
        closeOttWebView()

        try {
            playerView.player = null
        } catch (_: Exception) {
        }

        try {
            player?.release()
        } catch (_: Exception) {
        }

        player = null

        ottLogoCache.clear()

        if (::channelAdapter.isInitialized) {
            try {
                channelAdapter.shutdown()
            } catch (_: Exception) {
            }
        }

        super.onDestroy()
    }
}
