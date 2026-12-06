package com.pokerlanka.mixflix.core.util

import android.util.Log
import com.pokerlanka.mixflix.BuildConfig

/**
 * Single log tag for the app, so `adb logcat -s MixFlix` shows everything.
 * Debug messages only appear in debug builds; info, warnings and errors appear in all builds.
 */
object AppLog {
    private const val TAG = "MixFlix"

    fun d(message: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, message)
    }

    fun i(message: String) {
        Log.i(TAG, message)
    }

    fun w(message: String, error: Throwable? = null) {
        Log.w(TAG, message, error)
    }

    fun e(message: String, error: Throwable? = null) {
        Log.e(TAG, message, error)
    }
}
