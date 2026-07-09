package com.alice.assistant.ui.settings

import android.app.AlertDialog
import android.os.Bundle
import android.preference.PreferenceManager
import android.widget.ArrayAdapter
import android.widget.EditText
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.alice.assistant.databinding.ActivitySettingsBinding
import com.alice.assistant.databinding.DialogAddPrimeContactBinding
import com.alice.assistant.ui.main.PrimeContact
import com.alice.assistant.ui.main.PrimeContactAdapter
import org.json.JSONArray
import org.json.JSONObject

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private val voices = listOf("Aoede", "Charon", "Kore", "Fenrir", "Puck", "Leda", "Orus", "Zephyr")
    private val contacts = mutableListOf<PrimeContact>()
    private lateinit var contactAdapter: PrimeContactAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val prefs = PreferenceManager.getDefaultSharedPreferences(this)

        binding.spinnerVoice.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, voices)

        binding.etApiKey.setText(prefs.getString("api_key", ""))
        binding.etUserName.setText(prefs.getString("user_name", ""))

        val savedVoice = prefs.getString("voice", voices.first())
        binding.spinnerVoice.setSelection(voices.indexOf(savedVoice).coerceAtLeast(0))

        when (prefs.getString("personality_mode", "assistant")) {
            "warm" -> binding.radioWarm.isChecked = true
            "professional" -> binding.radioProfessional.isChecked = true
            else -> binding.radioAssistant.isChecked = true
        }

        contacts.addAll(loadContacts(prefs))
        contactAdapter = PrimeContactAdapter(contacts) { position ->
            contacts.removeAt(position)
            contactAdapter.notifyItemRemoved(position)
        }
        binding.rvPrimeContacts.layoutManager = LinearLayoutManager(this)
        binding.rvPrimeContacts.adapter = contactAdapter

        binding.btnAddContact.setOnClickListener { showAddContactDialog() }

        binding.btnSave.setOnClickListener {
            prefs.edit()
                .putString("api_key", binding.etApiKey.text.toString().trim())
                .putString("user_name", binding.etUserName.text.toString().trim())
                .putString("voice", voices[binding.spinnerVoice.selectedItemPosition])
                .putString("personality_mode", selectedPersonality())
                .putString("prime_contacts", saveContacts())
                .apply()
            finish()
        }
    }

    private fun selectedPersonality(): String = when (binding.radioPersonality.checkedRadioButtonId) {
        binding.radioWarm.id -> "warm"
        binding.radioProfessional.id -> "professional"
        else -> "assistant"
    }

    private fun showAddContactDialog() {
        val dialogBinding = DialogAddPrimeContactBinding.inflate(layoutInflater)
        AlertDialog.Builder(this)
            .setTitle("Add prime contact")
            .setView(dialogBinding.root)
            .setPositiveButton("Add") { _, _ ->
                val name = dialogBinding.etContactName.text.toString().trim()
                val number = dialogBinding.etContactNumber.text.toString().trim()
                if (name.isNotEmpty() && number.isNotEmpty()) {
                    contacts.add(PrimeContact(name, number))
                    contactAdapter.notifyItemInserted(contacts.size - 1)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun loadContacts(prefs: android.content.SharedPreferences): List<PrimeContact> {
        val raw = prefs.getString("prime_contacts", null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map {
                val obj = array.getJSONObject(it)
                PrimeContact(obj.getString("name"), obj.getString("number"))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveContacts(): String {
        val array = JSONArray()
        contacts.forEach {
            array.put(JSONObject().put("name", it.name).put("number", it.number))
        }
        return array.toString()
    }
}
