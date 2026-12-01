package com.lumascan.scanner.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lumascan.scanner.model.BarcodeFormatMode
import com.lumascan.scanner.model.CameraPowerProfile
import com.lumascan.scanner.model.ContrastMode
import com.lumascan.scanner.model.DuplicateGateMode
import com.lumascan.scanner.model.EvMode
import com.lumascan.scanner.model.FlashMode
import com.lumascan.scanner.model.ScanCaptureMode
import com.lumascan.scanner.model.ScannerPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.scannerDataStore: DataStore<Preferences> by preferencesDataStore(name = "lumascan_prefs")

class ScannerPreferencesRepository(
  private val context: Context,
) {
  val preferencesFlow: Flow<ScannerPreferences> = context.scannerDataStore.data.map(::readPreferences)

  suspend fun update(transform: (ScannerPreferences) -> ScannerPreferences) {
    context.scannerDataStore.edit { prefs ->
      val current = readPreferences(prefs)
      val next = transform(current)
      prefs[KEY_DEV_MODE] = next.developerModeEnabled
      prefs[KEY_DEFAULT_ZOOM] = next.defaultZoomRatio
      prefs[KEY_AUTO_ZOOM] = next.autoZoomEnabled
      prefs[KEY_DUPLICATE_GATE] = next.duplicateGateMode.name
      prefs[KEY_COOLDOWN_MS] = next.duplicateCooldownMs
      prefs[KEY_ONLY_MAPPED_ITEMS] = next.onlyMappedItems
      prefs[KEY_ALLOW_UNCHECKED_1D] = next.allowUnchecked1DFormats
      prefs[KEY_POWER_PROFILE] = next.cameraPowerProfile.name
      prefs[KEY_FLASH_MODE] = next.flashMode.name
      prefs[KEY_CONTRAST_MODE] = next.contrastMode.name
      prefs[KEY_HIGH_CONTRAST] = next.highContrastMode
      prefs[KEY_MONO_PREVIEW] = next.monochromePreviewInHighContrast
      prefs[KEY_EV_MODE] = next.evMode.name
      prefs[KEY_ANTI_GLARE_AUTO_EV] = next.antiGlareAutoEv
      prefs[KEY_TORCH_EV_STEPS] = next.torchEvSteps
      prefs[KEY_MANUAL_EV_STEPS] = next.manualEvSteps
      prefs[KEY_BEEP_ENABLED] = next.beepEnabled
      prefs[KEY_VIBRATE_ENABLED] = next.vibrateEnabled
      prefs[KEY_FLASH_SENSATION] = next.scannerFlashSensationEnabled
      prefs[KEY_FORMAT_MODE] = next.barcodeFormatMode.name
      prefs[KEY_CAPTURE_MODE] = next.scanCaptureMode.name
      prefs[KEY_WEBHOOK_ENABLED] = next.webhookEnabled
      prefs[KEY_WEBHOOK_URL] = next.webhookUrl
      prefs[KEY_IDLE_TIMEOUT_SEC] = next.idleTimeoutSeconds
      prefs[KEY_ALWAYS_ON] = next.alwaysOnMode
      prefs[KEY_VOLUME_TRIGGER] = next.volumeButtonTrigger
      prefs[KEY_TELEMETRY_OVERLAY] = next.showTelemetryOverlay
    }
  }

  private fun readPreferences(prefs: Preferences): ScannerPreferences = ScannerPreferences(
    developerModeEnabled = prefs[KEY_DEV_MODE] ?: false,
    defaultZoomRatio = prefs[KEY_DEFAULT_ZOOM] ?: 1.5f,
    autoZoomEnabled = prefs[KEY_AUTO_ZOOM] ?: true,
    duplicateGateMode = parseEnum(prefs[KEY_DUPLICATE_GATE], DuplicateGateMode.SCENE_CLEAR),
    duplicateCooldownMs = prefs[KEY_COOLDOWN_MS] ?: 1800L,
    onlyMappedItems = prefs[KEY_ONLY_MAPPED_ITEMS] ?: false,
    allowUnchecked1DFormats = prefs[KEY_ALLOW_UNCHECKED_1D] ?: false,
    cameraPowerProfile = parseEnum(prefs[KEY_POWER_PROFILE], CameraPowerProfile.BATTERY_SAVER),
    flashMode = parseEnum(prefs[KEY_FLASH_MODE], FlashMode.AUTO),
    contrastMode = parseEnum(prefs[KEY_CONTRAST_MODE], ContrastMode.AUTO),
    highContrastMode = prefs[KEY_HIGH_CONTRAST] ?: false,
    monochromePreviewInHighContrast = prefs[KEY_MONO_PREVIEW] ?: false,
    evMode = parseEnum(prefs[KEY_EV_MODE], EvMode.AUTO),
    antiGlareAutoEv = prefs[KEY_ANTI_GLARE_AUTO_EV] ?: true,
    torchEvSteps = prefs[KEY_TORCH_EV_STEPS] ?: -2,
    manualEvSteps = prefs[KEY_MANUAL_EV_STEPS] ?: 0,
    beepEnabled = prefs[KEY_BEEP_ENABLED] ?: true,
    vibrateEnabled = prefs[KEY_VIBRATE_ENABLED] ?: true,
    scannerFlashSensationEnabled = prefs[KEY_FLASH_SENSATION] ?: false,
    barcodeFormatMode = parseEnum(prefs[KEY_FORMAT_MODE], BarcodeFormatMode.AUTO_1D_PRIORITY),
    scanCaptureMode = parseEnum(prefs[KEY_CAPTURE_MODE], ScanCaptureMode.SINGLE_HOLD),
    webhookEnabled = prefs[KEY_WEBHOOK_ENABLED] ?: false,
    webhookUrl = prefs[KEY_WEBHOOK_URL] ?: "",
    idleTimeoutSeconds = prefs[KEY_IDLE_TIMEOUT_SEC] ?: 45,
    alwaysOnMode = prefs[KEY_ALWAYS_ON] ?: false,
    volumeButtonTrigger = prefs[KEY_VOLUME_TRIGGER] ?: true,
    showTelemetryOverlay = prefs[KEY_TELEMETRY_OVERLAY] ?: false,
  )

  private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T =
    if (raw == null) fallback else runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)

  companion object {
    private val KEY_DEV_MODE = booleanPreferencesKey("developer_mode_enabled")
    private val KEY_DEFAULT_ZOOM = floatPreferencesKey("default_zoom_ratio")
    private val KEY_AUTO_ZOOM = booleanPreferencesKey("auto_zoom_enabled")
    private val KEY_DUPLICATE_GATE = stringPreferencesKey("duplicate_gate_mode")
    private val KEY_COOLDOWN_MS = longPreferencesKey("duplicate_cooldown_ms")
    private val KEY_ONLY_MAPPED_ITEMS = booleanPreferencesKey("only_mapped_items")
    private val KEY_ALLOW_UNCHECKED_1D = booleanPreferencesKey("allow_unchecked_1d_formats")
    private val KEY_POWER_PROFILE = stringPreferencesKey("camera_power_profile")
    private val KEY_FLASH_MODE = stringPreferencesKey("flash_mode")
    private val KEY_CONTRAST_MODE = stringPreferencesKey("contrast_mode")
    private val KEY_HIGH_CONTRAST = booleanPreferencesKey("high_contrast_mode")
    private val KEY_MONO_PREVIEW = booleanPreferencesKey("monochrome_preview_in_high_contrast")
    private val KEY_EV_MODE = stringPreferencesKey("ev_mode")
    private val KEY_ANTI_GLARE_AUTO_EV = booleanPreferencesKey("anti_glare_auto_ev")
    private val KEY_TORCH_EV_STEPS = intPreferencesKey("torch_ev_steps")
    private val KEY_MANUAL_EV_STEPS = intPreferencesKey("manual_ev_steps")
    private val KEY_BEEP_ENABLED = booleanPreferencesKey("beep_enabled")
    private val KEY_VIBRATE_ENABLED = booleanPreferencesKey("vibrate_enabled")
    private val KEY_FLASH_SENSATION = booleanPreferencesKey("scanner_flash_sensation")
    private val KEY_FORMAT_MODE = stringPreferencesKey("barcode_format_mode")
    private val KEY_CAPTURE_MODE = stringPreferencesKey("scan_capture_mode_v2")
    private val KEY_WEBHOOK_ENABLED = booleanPreferencesKey("webhook_enabled")
    private val KEY_WEBHOOK_URL = stringPreferencesKey("webhook_url")
    private val KEY_IDLE_TIMEOUT_SEC = intPreferencesKey("idle_timeout_seconds")
    private val KEY_ALWAYS_ON = booleanPreferencesKey("always_on_mode")
    private val KEY_VOLUME_TRIGGER = booleanPreferencesKey("volume_button_trigger")
    private val KEY_TELEMETRY_OVERLAY = booleanPreferencesKey("show_telemetry_overlay")
  }
}
