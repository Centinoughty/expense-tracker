package com.expensetracker.app.data

import android.content.Context
import android.content.SharedPreferences
import com.expensetracker.core.model.UserSettings

interface LocalConfigStore {
    fun loadCachedUserSettings(): UserSettings
    fun saveCachedUserSettings(settings: UserSettings)
}

class ConfigPreferences(context: Context) : LocalConfigStore {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun loadCachedUserSettings(): UserSettings {
        return UserSettings(
            userName = prefs.getString(KEY_USER_NAME, "").orEmpty(),
            phoneNumber = prefs.getString(KEY_PHONE_NUMBER, "").orEmpty(),
            currencySymbol = prefs.getString(KEY_CURRENCY_SYMBOL, "₹") ?: "₹",
            profileImagePath = prefs.getString(KEY_PROFILE_IMAGE_PATH, "").orEmpty()
        )
    }

    override fun saveCachedUserSettings(settings: UserSettings) {
        prefs.edit()
            .putString(KEY_USER_NAME, settings.userName)
            .putString(KEY_PHONE_NUMBER, settings.phoneNumber)
            .putString(KEY_CURRENCY_SYMBOL, settings.currencySymbol)
            .putString(KEY_PROFILE_IMAGE_PATH, settings.profileImagePath)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "expense_tracker_prefs"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_PHONE_NUMBER = "phone_number"
        private const val KEY_CURRENCY_SYMBOL = "currency_symbol"
        private const val KEY_PROFILE_IMAGE_PATH = "profile_image_path"
    }
}
