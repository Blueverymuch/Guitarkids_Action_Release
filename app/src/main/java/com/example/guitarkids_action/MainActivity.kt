package com.example.guitarkids_action

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.animation.*
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import java.util.*

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var tvSubscribers: TextView
    private lateinit var tvSessionGain: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvFeedback: TextView
    private lateinit var tvHappyPeople: TextView
    private lateinit var btnAction: Button

    private var tts: TextToSpeech? = null
    private var isListening = false
    private var totalSubscribers = 150000
    private var sessionSubscribers = 0
    private var audioRecord: AudioRecord? = null
    private var recordingThread: Thread? = null

    private val handler = Handler(Looper.getMainLooper())
    private val PERMISSION_REQUEST_CODE = 101

    private var lastSoundTime = 0L
    private val AUTO_STOP_DELAY = 3000L // 3 seconds
    private var hasStartedPlaying = false

    private val cheerUpMessages = listOf(
        "끝내주는구먼!", "죽인다!", "아름다운 선율에 어깨가 들썩!",
        "사랑한다!", "불타는 손을 갖고 있구나!", "앵콜! 앵콜!"
    )
    private var lastCheerTime = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvSubscribers = findViewById(R.id.tvSubscribers)
        tvSessionGain = findViewById(R.id.tvSessionGain)
        tvStatus = findViewById(R.id.tvStatus)
        tvFeedback = findViewById(R.id.tvFeedback)
        tvHappyPeople = findViewById(R.id.tvHappyPeople)
        btnAction = findViewById(R.id.btnAction)

        updateSubscribersUI()

        tts = TextToSpeech(this, this)

        btnAction.setOnClickListener {
            if (isListening) {
                stopPerformance()
            } else {
                startPerformance()
            }
        }
    }

    private fun startPerformance() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), PERMISSION_REQUEST_CODE)
            return
        }

        isListening = true
        sessionSubscribers = 0
        hasStartedPlaying = false
        lastSoundTime = System.currentTimeMillis()
        updateSubscribersUI()
        
        btnAction.text = getString(R.string.stop_listening)
        tvStatus.text = getString(R.string.status_listening)
        tvFeedback.alpha = 0f
        tvHappyPeople.alpha = 0f
        tvSessionGain.visibility = TextView.VISIBLE

        val bufferSize = AudioRecord.getMinBufferSize(44100, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        audioRecord = AudioRecord(MediaRecorder.AudioSource.MIC, 44100, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize)

        audioRecord?.startRecording()

        recordingThread = Thread {
            val buffer = ShortArray(bufferSize)
            while (isListening) {
                val read = audioRecord?.read(buffer, 0, bufferSize) ?: 0
                if (read > 0) {
                    var max = 0
                    for (i in 0 until read) {
                        if (Math.abs(buffer[i].toInt()) > max) {
                            max = Math.abs(buffer[i].toInt())
                        }
                    }
                    
                    if (max > 2500) { // Guitar detected
                        lastSoundTime = System.currentTimeMillis()
                        hasStartedPlaying = true
                        handler.post {
                            tvStatus.text = getString(R.string.status_playing)
                            incrementSubscribers()
                            handleCheerUp()
                        }
                    } else if (hasStartedPlaying) {
                        // Check if we should auto-stop
                        val timeSinceLastSound = System.currentTimeMillis() - lastSoundTime
                        if (timeSinceLastSound > AUTO_STOP_DELAY) {
                            handler.post {
                                stopPerformance()
                            }
                        }
                    }
                }
            }
        }
        recordingThread?.start()
    }

    private fun handleCheerUp() {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastCheerTime > 4000) { // Every 4 seconds
            val message = cheerUpMessages.random()
            speak(message)
            lastCheerTime = currentTime
        }
    }

    private fun stopPerformance() {
        isListening = false
        btnAction.text = getString(R.string.start_listening)
        tvStatus.text = getString(R.string.status_idle)

        audioRecord?.stop()
        audioRecord?.release()
        audioRecord = null
        recordingThread = null

        showFinalEffects()
    }

    private fun incrementSubscribers() {
        val gain = (10..50).random()
        sessionSubscribers += gain
        totalSubscribers += gain
        updateSubscribersUI()
        
        // Pulse effect on the gain text
        val pulse = ScaleAnimation(1f, 1.2f, 1f, 1.2f, Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f)
        pulse.duration = 100
        tvSessionGain.startAnimation(pulse)
    }

    private fun updateSubscribersUI() {
        tvSubscribers.text = getString(R.string.subscribers_count, totalSubscribers)
        tvSessionGain.text = getString(R.string.session_gain, sessionSubscribers)
    }

    private fun showFinalEffects() {
        // 1. Show happy people animation
        tvHappyPeople.alpha = 1f
        val animation = AnimationUtils.loadAnimation(this, android.R.anim.fade_in)
        animation.duration = 1000
        
        val bounce = ScaleAnimation(0.8f, 1.1f, 0.8f, 1.1f, Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f)
        bounce.duration = 500
        bounce.repeatMode = Animation.REVERSE
        bounce.repeatCount = Animation.INFINITE
        
        tvHappyPeople.startAnimation(bounce)

        // 2. Show summary feedback
        val finalMessage = getString(R.string.feedback_final, sessionSubscribers)
        tvFeedback.text = finalMessage
        tvFeedback.animate().alpha(1f).setDuration(1000).start()

        // 3. TTS feedback
        speak("공연이 끝났습니다. $finalMessage")
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_ADD, null, null)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.KOREAN
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startPerformance()
            }
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
