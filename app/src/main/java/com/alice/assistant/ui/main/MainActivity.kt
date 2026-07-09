package com.alice.assistant.ui.main

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.preference.PreferenceManager
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.alice.assistant.ai.AudioEngine
import com.alice.assistant.ai.CommandParser
import com.alice.assistant.ai.GeminiLiveClient
import com.alice.assistant.ai.GeminiLiveListener
import com.alice.assistant.databinding.ActivityMainBinding
import com.alice.assistant.model.ChatMessage
import com.alice.assistant.service.AccessibilityHelperService
import com.alice.assistant.ui.settings.SettingsActivity
import com.alice.assistant.viewmodel.MainViewModel

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var geminiClient: GeminiLiveClient
    private lateinit var viewModel: MainViewModel
    private val audioEngine = AudioEngine()
    private val chatAdapter = ChatAdapter()
    private var micActive = false

    private val requiredPermissions = arrayOf(
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.CALL_PHONE,
        Manifest.permission.SEND_SMS,
        Manifest.permission.RECEIVE_SMS
    ).let {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) it + Manifest.permission.ANSWER_PHONE_CALLS else it
    }.let {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) it + Manifest.permission.POST_NOTIFICATIONS else it
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        viewModel = ViewModelProvider(this)[MainViewModel::class.java]

        binding.rvChat.layoutManager = LinearLayoutManager(this)
        binding.rvChat.adapter = chatAdapter

        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        geminiClient = GeminiLiveClient(prefs)
        geminiClient.listener = object : GeminiLiveListener {
            override fun onReady() {
                runOnUiThread { binding.orbView.setState(OrbState.LISTENING) }
            }

            override fun onUserTranscript(text: String) {
                runOnUiThread {
                    chatAdapter.addMessage(ChatMessage(text, fromUser = true, timestamp = System.currentTimeMillis()))
                    binding.rvChat.scrollToPosition(chatAdapter.itemCount - 1)
                    viewModel.execute(CommandParser.parse(text))
                }
            }

            override fun onAssistantTranscript(text: String) {
                runOnUiThread {
                    chatAdapter.addMessage(ChatMessage(text, fromUser = false, timestamp = System.currentTimeMillis()))
                    binding.rvChat.scrollToPosition(chatAdapter.itemCount - 1)
                    binding.orbView.setState(OrbState.SPEAKING)
                }
            }

            override fun onAudioChunk(pcm: ByteArray) {
                audioEngine.playPcm(pcm)
            }

            override fun onTurnComplete() {
                runOnUiThread { binding.orbView.setState(OrbState.LISTENING) }
            }

            override fun onError(message: String) {
                runOnUiThread { binding.orbView.setState(OrbState.IDLE) }
            }
        }
        audioEngine.onPcmCaptured = { geminiClient.sendMic(it) }

        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.btnMic.setOnClickListener { toggleMic() }

        binding.etMessage.setOnEditorActionListener { _, _, _ ->
            sendTypedMessage()
            true
        }

        ensurePermissions()
    }

    override fun onDestroy() {
        audioEngine.release()
        geminiClient.disconnect()
        super.onDestroy()
    }

    private fun toggleMic() {
        micActive = !micActive
        if (micActive) {
            geminiClient.connect()
            audioEngine.startCapture()
            binding.orbView.setState(OrbState.LISTENING)
        } else {
            audioEngine.stopCapture()
            geminiClient.disconnect()
            binding.orbView.setState(OrbState.IDLE)
        }
    }

    private fun sendTypedMessage() {
        val text = binding.etMessage.text.toString().trim()
        if (text.isEmpty()) return
        chatAdapter.addMessage(ChatMessage(text, fromUser = true, timestamp = System.currentTimeMillis()))
        binding.rvChat.scrollToPosition(chatAdapter.itemCount - 1)
        binding.etMessage.text.clear()
        if (!geminiClient.isConnected) geminiClient.connect()
        geminiClient.sendText(text)
        viewModel.execute(CommandParser.parse(text))
    }

    private fun ensurePermissions() {
        val missing = requiredPermissions.filter {
            checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }

        if (!AccessibilityHelperService.isEnabled(this)) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }
}
