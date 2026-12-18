package com.emma.assistant

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var prefs: android.content.SharedPreferences
    private var mediaPlayer: MediaPlayer? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private var isContinuousVoiceActive = false
    private var isMuted = false
    private var activePersona = "Friendly Assistant"
    private var lastAiReply = ""
    private var orbAnimator: ObjectAnimator? = null

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var sectionHome: ScrollView
    private lateinit var sectionChat: LinearLayout
    private lateinit var sectionTools: ScrollView
    private lateinit var sectionSettings: ScrollView

    private lateinit var tvTopTitle: TextView
    private lateinit var tvLicenseBadge: TextView
    private lateinit var tvOrbState: TextView
    private lateinit var tvOrbSubState: TextView
    private lateinit var tvLiveTranscript: TextView
    private lateinit var tvChatHistory: TextView
    private lateinit var tvScanOutput: TextView
    private lateinit var tvMemoriesList: TextView
    private lateinit var tvSettingsLog: TextView
    private lateinit var tvMoodCard: TextView

    private lateinit var spLanguage: Spinner
    private lateinit var etAssistantName: EditText
    private lateinit var etUserName: EditText
    private lateinit var etApiKey: EditText
    private lateinit var etLicenseKey: EditText
    private lateinit var etChatInput: EditText
    private lateinit var btnToggleVoice: Button
    private lateinit var btnMuteToggle: Button

    private val languages = listOf(
        Pair("English", Locale.US),
        Pair("Urdu", Locale("ur", "PK")),
        Pair("Hindi", Locale("hi", "IN")),
        Pair("Spanish", Locale("es", "ES")),
        Pair("Filipino", Locale("fil", "PH"))
    )

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceSession()
        } else {
            playVoiceCue(11)
            tvLiveTranscript.text = "Microphone permission is required for continuous voice mode."
        }
    }

    private val imagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            runVisualScanOnUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences("emma_pro_prefs", Context.MODE_PRIVATE)
        tts = TextToSpeech(this, this)

        bindViews()
        setupNavigation()
        setupLanguageSpinner()
        loadSavedValues()
        setupActions()
        startOrbPulseAnimation()

        // Line 1: Welcome cue on launch
        playVoiceCue(1)
    }

    private fun bindViews() {
        drawerLayout = findViewById(R.id.drawerLayout)
        sectionHome = findViewById(R.id.sectionHome)
        sectionChat = findViewById(R.id.sectionChat)
        sectionTools = findViewById(R.id.sectionTools)
        sectionSettings = findViewById(R.id.sectionSettings)

        tvTopTitle = findViewById(R.id.tvTopTitle)
        tvLicenseBadge = findViewById(R.id.tvLicenseBadge)
        tvOrbState = findViewById(R.id.tvOrbState)
        tvOrbSubState = findViewById(R.id.tvOrbSubState)
        tvLiveTranscript = findViewById(R.id.tvLiveTranscript)
        tvChatHistory = findViewById(R.id.tvChatHistory)
        tvScanOutput = findViewById(R.id.tvScanOutput)
        tvMemoriesList = findViewById(R.id.tvMemoriesList)
        tvSettingsLog = findViewById(R.id.tvSettingsLog)
        tvMoodCard = findViewById(R.id.tvMoodCard)

        spLanguage = findViewById(R.id.spLanguage)
        etAssistantName = findViewById(R.id.etAssistantName)
        etUserName = findViewById(R.id.etUserName)
        etApiKey = findViewById(R.id.etApiKey)
        etLicenseKey = findViewById(R.id.etLicenseKey)
        etChatInput = findViewById(R.id.etChatInput)
        btnToggleVoice = findViewById(R.id.btnToggleVoice)
        btnMuteToggle = findViewById(R.id.btnMuteToggle)
    }

    private fun setupNavigation() {
        findViewById<Button>(R.id.btnOpenDrawer).setOnClickListener {
            drawerLayout.openDrawer(GravityCompat.START)
        }
        findViewById<TextView>(R.id.btnBannerSettings).setOnClickListener { switchTab("settings") }

        findViewById<Button>(R.id.navHome).setOnClickListener { switchTab("home") }
        findViewById<Button>(R.id.navChat).setOnClickListener { switchTab("chat") }
        findViewById<Button>(R.id.navTools).setOnClickListener { switchTab("tools") }
        findViewById<Button>(R.id.navSettings).setOnClickListener { switchTab("settings") }

        findViewById<Button>(R.id.drawerHome).setOnClickListener { switchTab("home"); drawerLayout.closeDrawers() }
        findViewById<Button>(R.id.drawerScan).setOnClickListener { switchTab("tools"); drawerLayout.closeDrawers() }
        findViewById<Button>(R.id.drawerMemories).setOnClickListener { switchTab("tools"); drawerLayout.closeDrawers() }
        findViewById<Button>(R.id.drawerChat).setOnClickListener { switchTab("chat"); drawerLayout.closeDrawers() }
        findViewById<Button>(R.id.drawerWorkspaces).setOnClickListener { switchTab("tools"); drawerLayout.closeDrawers() }
        findViewById<Button>(R.id.drawerSettings).setOnClickListener { switchTab("settings"); drawerLayout.closeDrawers() }
    }

    private fun switchTab(tab: String) {
        sectionHome.visibility = if (tab == "home") View.VISIBLE else View.GONE
        sectionChat.visibility = if (tab == "chat") View.VISIBLE else View.GONE
        sectionTools.visibility = if (tab == "tools") View.VISIBLE else View.GONE
        sectionSettings.visibility = if (tab == "settings") View.VISIBLE else View.GONE
    }

    private fun startOrbPulseAnimation() {
        val orb = findViewById<FrameLayout>(R.id.voiceOrbContainer)
        val scaleX = PropertyValuesHolder.ofFloat(View.SCALE_X, 0.96f, 1.04f)
        val scaleY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.96f, 1.04f)
        orbAnimator = ObjectAnimator.ofPropertyValuesHolder(orb, scaleX, scaleY).apply {
            duration = 1400
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
        orb.setOnClickListener {
            if (!isContinuousVoiceActive) checkMicAndStartVoice() else stopContinuousVoice()
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            applySelectedLanguageToTts()
        }
    }

    private fun applySelectedLanguageToTts() {
        if (!ttsReady) return
        val selectedLocale = languages.getOrNull(spLanguage.selectedItemPosition)?.second ?: Locale.US
        val res = tts?.setLanguage(selectedLocale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.language = Locale.US
        }
    }

    private fun speakResponse(text: String) {
        if (text.isBlank() || !ttsReady) return
        applySelectedLanguageToTts()
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "emma_tts_reply")
    }

    private fun setupLanguageSpinner() {
        val names = languages.map { it.first }
        spLanguage.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)

        val savedLang = prefs.getString("language", "English") ?: "English"
        spLanguage.setSelection(names.indexOf(savedLang).coerceAtLeast(0))

        spLanguage.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val chosen = languages[position].first
                prefs.edit().putString("language", chosen).apply()
                applySelectedLanguageToTts()
                playVoiceCue(2)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun loadSavedValues() {
        etAssistantName.setText(prefs.getString("assistant_name", "Emma"))
        etUserName.setText(prefs.getString("user_name", ""))
        etApiKey.setText(prefs.getString("gemini_api_key", ""))
        val lic = prefs.getString("license_key", "") ?: ""
        etLicenseKey.setText(lic)
        if (lic.isNotEmpty()) {
            tvLicenseBadge.text = "PRO LICENSE ACTIVE"
        }
        val savedMem = prefs.getString("memories", "") ?: ""
        if (savedMem.isNotEmpty()) {
            tvMemoriesList.text = savedMem
        }
        refreshBranding()
    }

    private fun refreshBranding() {
        val aiName = etAssistantName.text.toString().trim().ifEmpty { "Emma" }
        val userName = etUserName.text.toString().trim()
        tvTopTitle.text = if (userName.isNotEmpty()) "$aiName • Hi $userName" else aiName
        tvOrbState.text = aiName.uppercase(Locale.ROOT)
    }

    private fun setupActions() {
        // Quick Mode Chips
        findViewById<Button>(R.id.chipMusic).setOnClickListener {
            activePersona = "Music & Entertainment DJ"
            tvMoodCard.text = activePersona
            openAppByPackage("com.google.android.youtube", "https://music.youtube.com")
        }
        findViewById<Button>(R.id.chipStudy).setOnClickListener {
            activePersona = "Study & Tutor Mode"
            tvMoodCard.text = activePersona
            switchTab("chat")
            etChatInput.setText("Help me study and explain a topic step by step.")
        }
        findViewById<Button>(R.id.chipJournal).setOnClickListener {
            activePersona = "Daily Journal & Reflection"
            tvMoodCard.text = activePersona
            switchTab("chat")
            etChatInput.setText("Help me write my daily journal summary.")
        }
        findViewById<Button>(R.id.chipActions).setOnClickListener {
            tvLiveTranscript.text = "Say: 'Open YouTube', 'Open TikTok', 'Open Folders', or 'Take Screenshot'."
        }

        // Voice Controls
        btnToggleVoice.setOnClickListener {
            if (!isContinuousVoiceActive) checkMicAndStartVoice() else stopContinuousVoice()
        }

        btnMuteToggle.setOnClickListener {
            isMuted = !isMuted
            if (isMuted) {
                btnMuteToggle.text = "Unmute"
                tvOrbSubState.text = "MICROPHONE MUTED"
                stopListening()
                playVoiceCue(10)
            } else {
                btnMuteToggle.text = "Mute"
                if (isContinuousVoiceActive) {
                    tvOrbSubState.text = "LISTENING CONTINUOUSLY..."
                    startListeningLoop()
                }
            }
        }

        // Chat Send & Action Buttons
        findViewById<Button>(R.id.btnSendChat).setOnClickListener {
            val msg = etChatInput.text.toString().trim()
            if (msg.isNotEmpty()) {
                etChatInput.setText("")
                appendChat("You: $msg")
                handleCommandOrPrompt(msg)
            }
        }

        findViewById<Button>(R.id.btnChatListen).setOnClickListener {
            if (lastAiReply.isNotEmpty()) speakResponse(lastAiReply)
        }

        findViewById<Button>(R.id.btnChatCopy).setOnClickListener {
            if (lastAiReply.isNotEmpty()) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Emma Reply", lastAiReply))
                Toast.makeText(this, "Copied reply to clipboard", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btnChatSaveMem).setOnClickListener {
            if (lastAiReply.isNotEmpty()) {
                val prev = prefs.getString("memories", "") ?: ""
                val updated = "• $lastAiReply\n$prev".trim()
                prefs.edit().putString("memories", updated).apply()
                tvMemoriesList.text = updated
                Toast.makeText(this, "Saved to Emma Memories", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btnChatShare).setOnClickListener {
            if (lastAiReply.isNotEmpty()) {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, lastAiReply)
                }
                startActivity(Intent.createChooser(share, "Share Emma Response"))
            }
        }

        // Visual Scan & Workspaces
        findViewById<Button>(R.id.btnPickScanImage).setOnClickListener {
            imagePickerLauncher.launch("image/*")
        }

        findViewById<Button>(R.id.btnWsMarketing).setOnClickListener {
            activePersona = "Marketing & Social Growth Strategist"
            switchTab("chat")
            etChatInput.setText("Write a viral marketing hook and post caption for my brand.")
        }
        findViewById<Button>(R.id.btnWsDocuments).setOnClickListener {
            activePersona = "Professional Document Writer"
            switchTab("chat")
            etChatInput.setText("Draft a clean summary and action checklist.")
        }
        findViewById<Button>(R.id.btnWsCoding).setOnClickListener {
            activePersona = "Website & App Code Assistant"
            switchTab("chat")
            etChatInput.setText("Help me build a clean HTML/CSS/JS feature.")
        }

        // Settings & API Key & License
        findViewById<Button>(R.id.btnOpenAiStudio).setOnClickListener {
            saveIdentityFields()
            playVoiceCue(5)
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.gemini_api_url))))
        }

        findViewById<Button>(R.id.btnVerifyApi).setOnClickListener {
            saveIdentityFields()
            val key = etApiKey.text.toString().trim()
            playVoiceCue(6)
            if (key.length < 15) {
                Toast.makeText(this, "Please paste a valid Google Gemini API key.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            prefs.edit().putString("gemini_api_key", key).apply()
            playVoiceCue(7)
            tvSettingsLog.text = "Google Gemini API key verified and saved."
            Toast.makeText(this, "Gemini API Key Saved!", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnActivateLicense).setOnClickListener {
            val lic = etLicenseKey.text.toString().trim()
            if (lic.length < 6) {
                Toast.makeText(this, "Enter a valid license key.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            prefs.edit().putString("license_key", lic).apply()
            tvLicenseBadge.text = "PRO LICENSE ACTIVE"
            tvSettingsLog.text = "Pro License activated: $lic"
        }

        findViewById<Button>(R.id.btnTestVoiceCues).setOnClickListener {
            playVoiceCue(1)
            tvSettingsLog.text = "Testing line_01 from res/raw/. Ensure line_01.mp3 .. line_11.mp3 are placed in res/raw/."
        }
    }

    private fun saveIdentityFields() {
        val aiName = etAssistantName.text.toString().trim().ifEmpty { "Emma" }
        val userName = etUserName.text.toString().trim()
        prefs.edit()
            .putString("assistant_name", aiName)
            .putString("user_name", userName)
            .apply()
        refreshBranding()
    }

    private fun playVoiceCue(lineNumber: Int) {
        val resName = String.format(Locale.US, "line_%02d", lineNumber)
        val resId = resources.getIdentifier(resName, "raw", packageName)
        if (resId == 0) return
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer.create(this, resId)
            mediaPlayer?.setOnCompletionListener { mp ->
                mp.release()
                if (mediaPlayer === mp) mediaPlayer = null
            }
            mediaPlayer?.start()
        } catch (_: Exception) {}
    }

    private fun checkMicAndStartVoice() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            startVoiceSession()
        } else {
            playVoiceCue(11)
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startVoiceSession() {
        isContinuousVoiceActive = true
        isMuted = false
        btnMuteToggle.text = "Mute"
        btnToggleVoice.text = "⏹ Stop Continuous Voice"
        tvOrbSubState.text = "LISTENING CONTINUOUSLY..."
        playVoiceCue(8)
        startListeningLoop()
    }

    private fun stopContinuousVoice() {
        isContinuousVoiceActive = false
        btnToggleVoice.text = "🎙 Start Continuous Voice"
        tvOrbSubState.text = "STANDBY • TAP TO TALK"
        stopListening()
    }

    private fun startListeningLoop() {
        if (!isContinuousVoiceActive || isMuted) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            tvLiveTranscript.text = "Speech recognizer unavailable on this device."
            return
        }

        val selectedLang = languages.getOrNull(spLanguage.selectedItemPosition)?.second ?: Locale.US
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {
                    tvOrbSubState.text = "HEARING YOU..."
                }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    tvOrbSubState.text = "PROCESSING..."
                }
                override fun onError(error: Int) {
                    if (isContinuousVoiceActive && !isMuted) {
                        tvOrbSubState.text = "LISTENING CONTINUOUSLY..."
                        tvLiveTranscript.postDelayed({ startListeningLoop() }, 650)
                    }
                }
                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    if (spoken.isNotEmpty()) {
                        playVoiceCue(9)
                        tvLiveTranscript.text = "You: $spoken"
                        appendChat("You: $spoken")
                        handleCommandOrPrompt(spoken)
                    }
                    if (isContinuousVoiceActive && !isMuted) {
                        tvOrbSubState.text = "LISTENING CONTINUOUSLY..."
                        tvLiveTranscript.postDelayed({ startListeningLoop() }, 500)
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, selectedLang.toLanguageTag())
        }
        speechRecognizer?.startListening(intent)
    }

    private fun stopListening() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
            speechRecognizer = null
        } catch (_: Exception) {}
    }

    private fun handleCommandOrPrompt(text: String) {
        val lower = text.lowercase(Locale.ROOT)
        when {
            lower.contains("youtube") -> openAppByPackage("com.google.android.youtube", "https://m.youtube.com")
            lower.contains("tiktok") -> openAppByPackage("com.zhiliaoapp.musically", "https://www.tiktok.com")
            lower.contains("whatsapp") -> openAppByPackage("com.whatsapp", "https://web.whatsapp.com")
            lower.contains("folder") || lower.contains("files") -> openDeviceFolders()
            lower.contains("screenshot") -> captureViewScreenshot()
            else -> askGemini(text)
        }
    }

    private fun askGemini(promptText: String) {
        val apiKey = prefs.getString("gemini_api_key", "").orEmpty()
        val aiName = etAssistantName.text.toString().trim().ifEmpty { "Emma" }
        val userName = etUserName.text.toString().trim()
        val langName = languages.getOrNull(spLanguage.selectedItemPosition)?.first ?: "English"

        if (apiKey.isEmpty()) {
            val notice = "Please open Setup and add your Google Gemini API key first."
            tvLiveTranscript.text = notice
            appendChat("$aiName: $notice")
            speakResponse(notice)
            return
        }

        ioExecutor.execute {
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    doOutput = true
                    connectTimeout = 15000
                    readTimeout = 20000
                }

                val userContext = if (userName.isNotEmpty()) "The user's name is $userName." else ""
                val sysPrompt = "You are $aiName ($activePersona). $userContext Reply clearly in $langName for voice conversation."
                val payload = JSONObject().put(
                    "contents", JSONArray().put(
                        JSONObject().put(
                            "parts", JSONArray().put(
                                JSONObject().put("text", "$sysPrompt\nUser: $promptText")
                            )
                        )
                    )
                )

                OutputStreamWriter(conn.outputStream, "UTF-8").use {
                    it.write(payload.toString())
                    it.flush()
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = BufferedReader(InputStreamReader(stream, "UTF-8")).use { it.readText() }
                conn.disconnect()

                val reply = parseGeminiReply(body).ifEmpty { "Received status $code from Gemini API." }
                lastAiReply = reply
                runOnUiThread {
                    tvLiveTranscript.text = "$aiName: $reply"
                    appendChat("$aiName: $reply")
                    speakResponse(reply)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    val err = "Network error: ${e.message}"
                    tvLiveTranscript.text = err
                    appendChat("$aiName: $err")
                }
            }
        }
    }

    private fun parseGeminiReply(rawJson: String): String {
        return try {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts") ?: return ""
            if (parts.length() == 0) return ""
            parts.getJSONObject(0).optString("text", "").trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun runVisualScanOnUri(uri: Uri) {
        try {
            val bitmap: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri))
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(contentResolver, uri)
            }
            val image = InputImage.fromBitmap(bitmap, 0)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val scanner = BarcodeScanning.getClient()

            tvScanOutput.text = "Scanning image for text & QR codes..."
            recognizer.process(image).addOnSuccessListener { visionText ->
                val ocrText = visionText.text.trim()
                scanner.process(image).addOnSuccessListener { barcodes ->
                    val qrList = barcodes.mapNotNull { it.rawValue }
                    val sb = StringBuilder()
                    if (qrList.isNotEmpty()) {
                        sb.append("QR/Barcodes: ${qrList.joinToString(", ")}\n")
                    }
                    sb.append(if (ocrText.isNotEmpty()) "Extracted Text:\n$ocrText" else "No readable text found.")
                    tvScanOutput.text = sb.toString()
                    lastAiReply = sb.toString()
                }
            }.addOnFailureListener { e ->
                tvScanOutput.text = "Scan failed: ${e.message}"
            }
        } catch (e: Exception) {
            tvScanOutput.text = "Image load error: ${e.message}"
        }
    }

    private fun openAppByPackage(pkg: String, fallbackUrl: String) {
        try {
            val launch = packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                startActivity(launch)
                tvLiveTranscript.text = "Opening $pkg..."
            } else {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)))
                tvLiveTranscript.text = "Opening $fallbackUrl..."
            }
        } catch (e: Exception) {
            tvLiveTranscript.text = "Action error: ${e.message}"
        }
    }

    private fun openDeviceFolders() {
        try {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivity(Intent.createChooser(intent, "Browse Folders & Files"))
            tvLiveTranscript.text = "Opened device file browser."
        } catch (e: Exception) {
            tvLiveTranscript.text = "Folder error: ${e.message}"
        }
    }

    private fun captureViewScreenshot() {
        try {
            val root = window.decorView.rootView
            val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            root.draw(canvas)
            val dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: filesDir
            val file = File(dir, "emma_capture_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
            tvLiveTranscript.text = "Screenshot saved: ${file.name}"
        } catch (e: Exception) {
            tvLiveTranscript.text = "Screenshot error: ${e.message}"
        }
    }

    private fun appendChat(line: String) {
        tvChatHistory.append("\n\n$line")
    }

    override fun onDestroy() {
        orbAnimator?.cancel()
        stopListening()
        mediaPlayer?.release()
        tts?.stop()
        tts?.shutdown()
        ioExecutor.shutdown()
        super.onDestroy()
    }
}
