package com.rizzai.app

import android.app.Application
import com.rizzai.app.db.ProfileRepository

/**
 * Application class providing singleton access to shared dependencies.
 */
class RizzAIApplication : Application() {

    lateinit var profileRepository: ProfileRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        profileRepository = ProfileRepository(this)
    }

    companion object {
        lateinit var instance: RizzAIApplication
            private set
    }
}
