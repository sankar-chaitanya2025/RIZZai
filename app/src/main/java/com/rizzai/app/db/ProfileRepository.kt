package com.rizzai.app.db

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Repository wrapper for Profile DAO operations.
 * All methods run on IO dispatcher for thread safety.
 */
class ProfileRepository(context: Context) {

    private val dao: ProfileDao = RizzDatabase.getInstance(context).profileDao()

    suspend fun getById(id: String): Profile? = withContext(Dispatchers.IO) {
        dao.getById(id)
    }

    suspend fun insert(profile: Profile) = withContext(Dispatchers.IO) {
        dao.insert(profile)
    }

    suspend fun update(profile: Profile) = withContext(Dispatchers.IO) {
        dao.update(profile)
    }

    suspend fun getAll(): List<Profile> = withContext(Dispatchers.IO) {
        dao.getAll()
    }

    suspend fun deleteById(id: String) = withContext(Dispatchers.IO) {
        dao.deleteById(id)
    }

    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        dao.deleteAll()
    }
}
