package com.protonholograms

import com.protonholograms.natives.Native
import io.fairyproject.FairyLaunch
import io.fairyproject.log.Log
import io.fairyproject.plugin.Plugin

@FairyLaunch
class ProtonHolograms : Plugin() {

    override fun onPluginEnable() {
        val platform = Native.load(dataFolder.resolve("natives").toFile())
        if (platform == null) {
            Log.error("ProtonHolograms cannot run on this server (${Native.system()}). It needs Windows, Linux or macOS on an x64 or ARM64 processor.")
            return
        }
        val version = ProtonHolograms::class.java.`package`?.implementationVersion ?: "unknown"
        Log.info("ProtonHolograms $version is ready on $platform with native ${Native.version()}.")
    }
}
