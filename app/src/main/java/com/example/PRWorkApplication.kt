package com.example

import android.app.Application
import com.example.browser.RestrictedWebViewFactory
import com.example.data.AppDatabase
import com.example.data.AppRepository
import com.example.data.PreferencesRepository
import com.example.service.AutoTaskEngine
import com.example.service.ScriptAssetLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PRWorkApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var repository: AppRepository
        private set

    lateinit var webViewFactory: RestrictedWebViewFactory
        private set

    lateinit var scriptLoader: ScriptAssetLoader
        private set

    lateinit var engine: AutoTaskEngine
        private set

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.getInstance(this)
        val prefs = PreferencesRepository(this)
        repository = AppRepository(db, prefs)
        webViewFactory = RestrictedWebViewFactory(this, repository)
        scriptLoader = ScriptAssetLoader(this, repository)
        engine = AutoTaskEngine(webViewFactory, scriptLoader, repository)

        appScope.launch {
            scriptLoader.seedCatalog()
        }
    }

    override fun onTerminate() {
        webViewFactory.destroyAll()
        super.onTerminate()
    }
}
