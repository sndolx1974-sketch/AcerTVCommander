package `in`.acertv.commander

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reversible, profile-aware maintenance coordinator.
 *
 * This first implementation deliberately performs only a read-only inventory,
 * persists a restore snapshot, and requests PackageManager cache trimming.
 * Package disabling and HOME replacement remain gated until a device profile
 * has a tested allowlist and a verified recovery route.
 */
internal object TvOptimisationEngine {
    data class ShellResult(val success: Boolean, val stdout: String = "", val stderr: String = "")
    data class Report(
        val device: String,
        val profile: String,
        val backupSaved: Boolean,
        val animationScales: String,
        val cacheTrim: String,
        val debloat: String,
        val launcher: String,
        val details: List<String>
    ) {
        fun asPlainText(): String = buildString {
            appendLine("TV maintenance report")
            appendLine("Device: $device")
            appendLine("Profile: $profile")
            appendLine("Restore snapshot: ${if (backupSaved) "saved" else "not saved"}")
            appendLine("Animation settings: $animationScales")
            appendLine("Cache maintenance: $cacheTrim")
            appendLine("App cleanup: $debloat")
            appendLine("Launcher: $launcher")
            details.forEach { appendLine("• $it") }
        }
    }

    private const val BACKUP_KEY = "latest_tv_restore_snapshot_v1"

    suspend fun runSafeMaintenance(
        preferences: SharedPreferences,
        shell: suspend (String) -> ShellResult
    ): Report {
        val inventoryCommand = """
            echo __MODEL__; getprop ro.product.model
            echo __MANUFACTURER__; getprop ro.product.manufacturer
            echo __DEVICE__; getprop ro.product.device
            echo __FINGERPRINT__; getprop ro.build.fingerprint
            echo __ANDROID__; getprop ro.build.version.release
            echo __PACKAGES__; pm list packages
            echo __DISABLED__; pm list packages -d
            echo __HOME__; cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
            echo __WINDOW_ANIMATION__; settings get global window_animation_scale
            echo __TRANSITION_ANIMATION__; settings get global transition_animation_scale
            echo __ANIMATOR_DURATION__; settings get global animator_duration_scale
        """.trimIndent()
        val inventory = shell(inventoryCommand)
        if (!inventory.success) {
            throw IllegalStateException(inventory.stderr.ifBlank { "The TV inventory could not be read." })
        }

        fun section(marker: String, next: String? = null): String {
            val tail = inventory.stdout.substringAfter("$marker\n", "")
            return if (next == null) tail.trim() else tail.substringBefore("$next\n").trim()
        }

        val model = section("__MODEL__", "__MANUFACTURER__").lineSequence().firstOrNull().orEmpty()
        val manufacturer = section("__MANUFACTURER__", "__DEVICE__").lineSequence().firstOrNull().orEmpty()
        val device = section("__DEVICE__", "__FINGERPRINT__").lineSequence().firstOrNull().orEmpty()
        val fingerprint = section("__FINGERPRINT__", "__ANDROID__").lineSequence().firstOrNull().orEmpty()
        val android = section("__ANDROID__", "__PACKAGES__").lineSequence().firstOrNull().orEmpty()
        val packages = section("__PACKAGES__", "__DISABLED__").lineSequence()
            .map { it.trim().removePrefix("package:") }
            .filter { it.matches(Regex("[A-Za-z0-9._]+")) }.toSet()
        val disabled = section("__DISABLED__", "__HOME__").lineSequence()
            .map { it.trim().removePrefix("package:") }
            .filter { it.matches(Regex("[A-Za-z0-9._]+")) }.toSet()
        val home = section("__HOME__", "__WINDOW_ANIMATION__").lineSequence().firstOrNull().orEmpty()
        val windowScale = section("__WINDOW_ANIMATION__", "__TRANSITION_ANIMATION__").lineSequence().firstOrNull()?.takeIf { it.matches(Regex("[0-9]+(\\.[0-9]+)?")) } ?: "1.0"
        val transitionScale = section("__TRANSITION_ANIMATION__", "__ANIMATOR_DURATION__").lineSequence().firstOrNull()?.takeIf { it.matches(Regex("[0-9]+(\\.[0-9]+)?")) } ?: "1.0"
        val animatorScale = section("__ANIMATOR_DURATION__").lineSequence().firstOrNull()?.takeIf { it.matches(Regex("[0-9]+(\\.[0-9]+)?")) } ?: "1.0"

        val exactAcerR4g = device.equals("R4_GTV", true) &&
            fingerprint.contains("ACER_NFF/R4_GTV:14/", true)
        val profile = if (exactAcerR4g) "Acer R4G / Google TV / Android 14 (restricted)" else "Uncertified device profile (conservative)"

        // Store original package states and HOME target on the phone before any write operation.
        val snapshot = JSONObject().apply {
            put("schema", 1)
            put("capturedAt", System.currentTimeMillis())
            put("manufacturer", manufacturer)
            put("model", model)
            put("device", device)
            put("android", android)
            put("fingerprint", fingerprint)
            put("homeActivity", home)
            put("windowAnimationScale", windowScale)
            put("transitionAnimationScale", transitionScale)
            put("animatorDurationScale", animatorScale)
            put("installedPackages", JSONArray(packages.sorted()))
            put("disabledPackages", JSONArray(disabled.sorted()))
            put("enabledPackages", JSONArray((packages - disabled).sorted()))
        }
        val backupSaved = preferences.edit().putString(BACKUP_KEY, snapshot.toString()).commit()
        if (!backupSaved) throw IllegalStateException("Could not save the restore snapshot. No TV changes were made.")

        val details = mutableListOf<String>()
        details += "Inventory captured: ${packages.size} installed packages; ${disabled.size} already disabled."
        details += "Original Home activity recorded: ${home.ifBlank { "not reported" }}."

        val animationChecks = listOf(
            "window_animation_scale" to "Window animation",
            "transition_animation_scale" to "Transition animation",
            "animator_duration_scale" to "Animator duration"
        ).map { (setting, label) ->
            val result = shell("settings put global $setting 0.5 && settings get global $setting")
            val actual = result.stdout.trim().lineSequence().lastOrNull().orEmpty()
            Triple(label, actual, result.success && actual == "0.5")
        }
        val passedAnimations = animationChecks.count { it.third }
        val animationScales = when (passedAnimations) {
            3 -> "Applied — all three settings verified at 0.5x. Original values saved for restore."
            0 -> "Blocked — none of the three settings could be verified at 0.5x. Check TV firmware/ADB permissions."
            else -> "Partially applied — $passedAnimations of 3 settings verified at 0.5x."
        } + animationChecks.joinToString(separator = "; ", prefix = " (") { (label, actual, ok) ->
            "$label: ${if (ok) "0.5x" else actual.ifBlank { "unavailable" }}"
        } + ")"
        details += "Animation settings: $animationScales"

        // Exact-profile policy currently has no approved package IDs. Unknown profiles also have none.
        val approvedDisablePackages = emptySet<String>()
        val candidates = approvedDisablePackages.intersect(packages - disabled)
        var debloat = "Skipped — no packages are approved for this exact device profile."
        if (candidates.isNotEmpty()) {
            // Future profile allowlists must add explicit per-package verification and rollback here.
            debloat = "Skipped — package action adapter is not enabled."
        }

        // PackageManager cache trim is cache-only; never use pm clear or filesystem deletion.
        val cacheResult = shell("pm trim-caches 256M")
        val cacheTrim = if (cacheResult.success) {
            "Requested; PackageManager accepted the cache-trim command."
        } else {
            "Unavailable / blocked: ${cacheResult.stderr.ifBlank { cacheResult.stdout }.ifBlank { "TV rejected the request." }}"
        }
        details += "No app data, accounts, settings or downloads were cleared."
        details += "No packages were disabled or uninstalled."
        details += "No launcher or setup-wizard package was changed."

        val launcher = if (exactAcerR4g) {
            "Skipped — this firmware profile has a documented Home/boot risk; stock launcher and setup wizard remain untouched."
        } else {
            "Skipped — a launcher APK and device-specific boot verification are required."
        }

        return Report(
            device = listOf(manufacturer, model, device).filter { it.isNotBlank() }.joinToString(" / ").ifBlank { "Unknown TV" },
            profile = profile,
            backupSaved = true,
            animationScales = animationScales,
            cacheTrim = cacheTrim,
            debloat = debloat,
            launcher = launcher,
            details = details
        )
    }

    suspend fun restoreAnimationScales(preferences: SharedPreferences, shell: suspend (String) -> ShellResult): ShellResult {
        val snapshot = latestSnapshot(preferences) ?: return ShellResult(false, stderr = "No restore snapshot exists.")
        val window = snapshot.optString("windowAnimationScale", "1.0")
        val transition = snapshot.optString("transitionAnimationScale", "1.0")
        val animator = snapshot.optString("animatorDurationScale", "1.0")
        val safe = Regex("[0-9]+(\\.[0-9]+)?")
        if (!safe.matches(window) || !safe.matches(transition) || !safe.matches(animator)) return ShellResult(false, stderr = "Saved animation values are invalid.")
        return shell("settings put global window_animation_scale $window; settings put global transition_animation_scale $transition; settings put global animator_duration_scale $animator")
    }

    fun latestSnapshot(preferences: SharedPreferences): JSONObject? =
        preferences.getString(BACKUP_KEY, null)?.let {
            runCatching { JSONObject(it) }.getOrNull()
        }
}
