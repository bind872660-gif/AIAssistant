package com.example.assistant

import android.app.Activity
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.*
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var output: TextView
    private lateinit var tts: TextToSpeech

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        output = TextView(this).apply { textSize = 18f }
        val input = EditText(this).apply { hint = "Command likhein" }
        val send = Button(this).apply {
            text = "Run"
            setOnClickListener { handle(input.text.toString()) }
        }
        val mic = Button(this).apply {
            text = "🎤 बोलें"
            setOnClickListener { listen() }
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 40)
            listOf(input, send, mic, output).forEach { addView(it) }
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(box)
        })
        tts = TextToSpeech(this) {
            if (it == TextToSpeech.SUCCESS) tts.language = Locale("hi", "IN")
        }
    }

    private fun listen() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        try { startActivityForResult(i, 1) }
        catch (e: Exception) { say("Voice recognition उपलब्ध नहीं है") }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1 && resultCode == RESULT_OK) {
            data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()?.let { handle(it) }
        }
    }

    private fun handle(command: String) {
        val text = command.trim()
        val c = text.lowercase()
        fun has(vararg words: String) = words.any { it in c }

        val msg = Regex(
            """^(whatsapp|व्हाट्सएप|व्हाट्सऐप|sms)\s*(?:message|मैसेज)?\s+(\+?\d[\d -]{8,}\d)\s+(.+)$""",
            RegexOption.IGNORE_CASE
        ).find(text)

        when {
            msg != null -> {
                val (app, rawNumber, body) = msg.destructured
                var number = rawNumber.filter { it.isDigit() }
                if (number.length == 10) number = "91$number"
                if (app.equals("sms", true)) {
                    open(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:+$number"))
                        .putExtra("sms_body", body))
                } else {
                    web("https://wa.me/$number?text=${Uri.encode(body)}")
                }
            }
            c.startsWith("note ") || c.startsWith("नोट ") -> {
                getPreferences(MODE_PRIVATE).edit()
                    .putString("note", text.substringAfter(" ")).apply()
                say("Note save हो गया")
            }
            c == "note" || c == "नोट" ->
                say(getPreferences(MODE_PRIVATE).getString("note", "कोई note नहीं है")!!)
            has("torch", "टॉर्च") -> torch(!has("off", "band", "बंद", "ऑफ"))
            has("volume", "वॉल्यूम", "आवाज़") -> {
                val down = has("kam", "down", "कम")
                getSystemService(AudioManager::class.java).adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    if (down) AudioManager.ADJUST_LOWER else AudioManager.ADJUST_RAISE,
                    AudioManager.FLAG_SHOW_UI)
            }
            has("whatsapp", "व्हाट्सएप", "व्हाट्सऐप") -> app("com.whatsapp")
            has("music", "म्यूजिक", "गाना") -> app("com.google.android.apps.youtube.music")
            has("youtube", "यूट्यूब") -> app("com.google.android.youtube")
            has("camera", "कैमरा") ->
                open(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            has("alarm", "अलार्म") -> open(Intent(AlarmClock.ACTION_SET_ALARM))
            has("weather", "मौसम", "वेदर") ->
                web("https://www.google.com/search?q=weather")
            has("map", "मैप") -> app("com.google.android.apps.maps")
            has("translate", "ट्रांसलेट", "अनुवाद") ->
                app("com.google.android.apps.translate")
            has("screenshot", "स्क्रीनशॉट") ->
                say("Screenshot के लिए MediaProjection permission flow चाहिए")
            else -> say("AI Chat backend अभी configured नहीं है")
        }
    }

    private fun torch(on: Boolean) {
        try {
            val cm = getSystemService(CameraManager::class.java)
            val id = cm.cameraIdList.first {
                cm.getCameraCharacteristics(it)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            cm.setTorchMode(id, on)
            say(if (on) "टॉर्च चालू" else "टॉर्च बंद")
        } catch (e: Exception) { say("टॉर्च उपलब्ध नहीं है") }
    }

    private fun app(pkg: String) {
        val i = packageManager.getLaunchIntentForPackage(pkg)
        if (i != null) open(i) else say("यह app install नहीं है")
    }

    private fun web(url: String) = open(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    private fun open(i: Intent) {
        try { startActivity(i) }
        catch (e: Exception) { say("यह काम करने वाला app नहीं मिला") }
    }

    private fun say(s: String) {
        output.text = s
        tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, "reply")
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }
}
