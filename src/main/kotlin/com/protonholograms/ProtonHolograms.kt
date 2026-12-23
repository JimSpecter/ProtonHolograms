package com.protonholograms

import com.protonholograms.natives.Native
import io.fairyproject.FairyLaunch
import io.fairyproject.log.Log
import io.fairyproject.plugin.Plugin
import org.bukkit.Bukkit

@FairyLaunch
class ProtonHolograms : Plugin() {

    private var platform: String? = null
    private var nativeVersion: String? = null

    override fun onPreEnable() {
        try {
            platform = Native.load(dataFolder.resolve("natives").toFile())
            if (platform != null) nativeVersion = Native.version()
        } catch (e: Throwable) {
            platform = null
            Log.error("ProtonHolograms could not load its native part on this server (${Native.system()}) because ${e.message}. It stays off.")
            switchOff()
            return
        }
        if (platform == null) {
            Log.error("ProtonHolograms cannot run on this server (${Native.system()}). It runs on Windows x64, Linux x64 or ARM64, and macOS. It stays off.")
            switchOff()
        }
    }

    override fun onPluginEnable() {
        val running = platform ?: return
        val version = ProtonHolograms::class.java.`package`?.implementationVersion ?: "unknown"
        Log.info("ProtonHolograms $version is ready on $running with native $nativeVersion.")
    }

    private fun switchOff() {
        val manager = Bukkit.getPluginManager()
        manager.getPlugin("ProtonHolograms")?.let(manager::disablePlugin)
    }
}
