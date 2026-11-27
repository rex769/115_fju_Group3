package com.example.smartfridge

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.smartfridge.data.Prefs
import java.util.Locale

/** 文字轉語音。語音開關關閉時不播報；畫面一律保留文字版。 */
class Speaker(context: Context, private val prefs: Prefs) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(context.applicationContext, this)
    /** Compose 狀態：引擎初始化完成後，畫面上的「朗讀」按鈕會自動出現 */
    var engineReady by mutableStateOf(false)
        private set

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val lang = tts.setLanguage(Locale.TAIWAN)
            tts.setSpeechRate(0.9f)
            engineReady = lang != TextToSpeech.LANG_MISSING_DATA && lang != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    val available get() = engineReady && prefs.now.voice

    fun speak(text: String) {
        if (available) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "fresh")
    }

    fun stop() = tts.stop()
}
