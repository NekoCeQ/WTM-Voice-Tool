package com.wtmt.voicechanger

import android.app.Application
import com.topjohnwu.superuser.Shell
import com.wtmt.voicechanger.adapter.PcVoicePackAdapter
import com.wtmt.voicechanger.adb.AdbNetworkGuard
import com.wtmt.voicechanger.data.ConfigStore
import com.wtmt.voicechanger.data.VoicePackRepository
import com.wtmt.voicechanger.storage.StorageManager
import com.wtmt.voicechanger.util.AppLogger

class WtmVoiceApp : Application() {

    lateinit var configStore: ConfigStore
        private set
    lateinit var storageManager: StorageManager
        private set
    lateinit var voicePackRepository: VoicePackRepository
        private set
    lateinit var pcVoicePackAdapter: PcVoicePackAdapter
        private set

    override fun onCreate() {
        super.onCreate()
        configStore = ConfigStore(this)
        AppLogger.init(this, configStore.current.enableDiagnosticLogging)
        AdbNetworkGuard.init(this)
        storageManager = StorageManager(this, configStore)
        voicePackRepository = VoicePackRepository(this, configStore, storageManager)
        pcVoicePackAdapter = PcVoicePackAdapter(this, storageManager, configStore, voicePackRepository)
    }

    companion object {
        init {
            Shell.enableVerboseLogging = BuildConfig.DEBUG
            Shell.setDefaultBuilder(
                Shell.Builder.create()
                    .setFlags(Shell.FLAG_MOUNT_MASTER)
                    .setTimeout(20)
            )
        }
    }
}
