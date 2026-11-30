package com.example

import android.app.Application
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class SwiftKeyMApp : Application() {

    init {
        instance = this
    }

    override fun onCreate() {
        super.onCreate()
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val crashFile = File(filesDir, "last_crash.txt")
                crashFile.writeText("CRASH AT ${System.currentTimeMillis()}:\n${sw.toString()}")
            } catch (_: Throwable) {
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        @JvmStatic
        lateinit var instance: SwiftKeyMApp
            private set
    }
}
