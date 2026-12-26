package com.damda.app

import android.app.Application
import androidx.room.Room
import com.damda.core.currency.ExchangeRateStore
import com.damda.core.data.DamdaRepository
import com.damda.core.database.DamdaDatabase
import com.damda.core.datastore.DamdaPreferences
import com.damda.core.notification.DamdaNotificationChannels
import com.damda.core.parser.AndroidWebViewHtmlFetcher
import com.damda.core.parser.UrlParserEngine
import com.damda.feature.sync.DamdaSyncRepositoryProvider
import com.damda.feature.sync.DamdaSyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DamdaAppContainer(application: Application) {
    private val database: DamdaDatabase = Room.databaseBuilder(
        application,
        DamdaDatabase::class.java,
        "damda.db",
    ).addMigrations(
        DamdaDatabase.MIGRATION_1_2,
        DamdaDatabase.MIGRATION_2_3,
        DamdaDatabase.MIGRATION_3_4,
    ).build()

    private val preferences = DamdaPreferences(application)
    private val parserEngine = UrlParserEngine(
        webViewFetcher = AndroidWebViewHtmlFetcher(application),
    )

    val repository: DamdaRepository = DamdaRepository(
        database = database,
        preferences = preferences,
        parserEngine = parserEngine,
    )
}

class DamdaApplication : Application(), DamdaSyncRepositoryProvider {
    lateinit var container: DamdaAppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun provideDamdaRepository(): DamdaRepository = container.repository

    override fun onCreate() {
        super.onCreate()
        container = DamdaAppContainer(this)
        DamdaNotificationChannels.registerChannels(this)
        appScope.launch {
            ExchangeRateStore.refreshDailyRatesIfNeeded()
            container.repository.ensureDefaultFolders()
            val settings = container.repository.getSyncSettingsOnce()
            if (settings.remoteRulesUrl.isNotBlank()) {
                runCatching { container.repository.syncRemoteParserRules(settings.remoteRulesUrl) }
            }
            DamdaSyncScheduler.schedule(
                context = this@DamdaApplication,
                interval = settings.interval,
                wifiOnly = settings.wifiOnly,
            )
        }
    }
}
