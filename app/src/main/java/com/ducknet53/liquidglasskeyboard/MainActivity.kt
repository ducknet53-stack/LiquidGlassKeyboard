package com.ducknet53.liquidglasskeyboard

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: KeyboardPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = KeyboardPreferences(this)
        applyTheme()
        setContentView(R.layout.activity_main)

        findViewById<Button>(R.id.btn_enable).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        findViewById<Button>(R.id.btn_select).setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }

        val languageGroup = findViewById<RadioGroup>(R.id.language_group)
        if (prefs.language == KeyboardPreferences.LANG_EN) {
            languageGroup.check(R.id.lang_en)
        } else {
            languageGroup.check(R.id.lang_tr)
        }
        languageGroup.setOnCheckedChangeListener { _, checkedId ->
            prefs.language = if (checkedId == R.id.lang_en) {
                KeyboardPreferences.LANG_EN
            } else {
                KeyboardPreferences.LANG_TR
            }
        }

        val themeGroup = findViewById<RadioGroup>(R.id.theme_group)
        when (prefs.theme) {
            KeyboardPreferences.THEME_DARK -> themeGroup.check(R.id.theme_dark)
            KeyboardPreferences.THEME_LIGHT -> themeGroup.check(R.id.theme_light)
            else -> themeGroup.check(R.id.theme_system)
        }
        themeGroup.setOnCheckedChangeListener { _, checkedId ->
            prefs.theme = when (checkedId) {
                R.id.theme_dark -> KeyboardPreferences.THEME_DARK
                R.id.theme_light -> KeyboardPreferences.THEME_LIGHT
                else -> KeyboardPreferences.THEME_SYSTEM
            }
            applyTheme()
        }

        val heightLabel = findViewById<TextView>(R.id.height_label)
        val heightSeek = findViewById<SeekBar>(R.id.height_seekbar)
        heightSeek.progress = prefs.heightDp - 200
        heightLabel.text = getString(R.string.title_height) + ": ${prefs.heightDp}dp"
        heightSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                prefs.heightDp = 200 + progress
                heightLabel.text = getString(R.string.title_height) + ": ${prefs.heightDp}dp"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        val vibrationSwitch = findViewById<Switch>(R.id.vibration_switch)
        vibrationSwitch.isChecked = prefs.vibrationEnabled
        vibrationSwitch.setOnCheckedChangeListener { _, checked ->
            prefs.vibrationEnabled = checked
        }
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun applyTheme() {
        AppCompatDelegate.setDefaultNightMode(
            when (prefs.theme) {
                KeyboardPreferences.THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
                KeyboardPreferences.THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }

    private fun updateStatus() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val myId = "$packageName/.LiquidGlassKeyboardService"
        val enabled = imm.enabledInputMethodList.any { it.id == myId }
        val current = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        ) ?: ""
        val isCurrent = current == myId
        val status = findViewById<TextView>(R.id.status_text)
        val enabledText = if (enabled) {
            getString(R.string.status_enabled)
        } else {
            getString(R.string.status_not_enabled)
        }
        val currentText = if (isCurrent) {
            getString(R.string.status_current)
        } else {
            getString(R.string.status_not_current)
        }
        status.text = "$enabledText\n$currentText"
    }
}
