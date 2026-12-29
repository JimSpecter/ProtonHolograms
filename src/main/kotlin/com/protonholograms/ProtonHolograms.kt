package com.protonholograms

import com.protonholograms.natives.Native
import io.fairyproject.FairyLaunch
import io.fairyproject.plugin.Plugin
import org.bukkit.Bukkit
import org.bukkit.permissions.Permission
import org.bukkit.permissions.PermissionDefault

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
            Console.error("ProtonHolograms could not load its native part on this server (${Native.system()}) because ${e.message}. It stays off.")
            switchOff()
            return
        }
        if (platform == null) {
            Console.error("ProtonHolograms cannot run on this server (${Native.system()}). It runs on Windows x64, Linux x64 or ARM64, and macOS. It stays off.")
            switchOff()
        }
    }

    override fun onPluginEnable() {
        val running = platform ?: return
        val manager = Bukkit.getPluginManager()
        PERMISSIONS.filter { manager.getPermission(it.name) == null }.forEach(manager::addPermission)
        val version = ProtonHolograms::class.java.`package`?.implementationVersion ?: "unknown"
        Console.info("ProtonHolograms $version is ready on $running with native $nativeVersion.")
    }

    override fun onPluginDisable() {
        val manager = Bukkit.getPluginManager()
        PERMISSIONS.forEach(manager::removePermission)
    }

    private fun switchOff() {
        val manager = Bukkit.getPluginManager()
        manager.getPlugin("ProtonHolograms")?.let(manager::disablePlugin)
    }

    private companion object {
        val PERMISSIONS = listOf(
            Permission("protonholograms.use", "Lets a player use the /ph command.", PermissionDefault.OP),
            Permission("protonholograms.admin.create", "Lets a player place holograms with /ph create.", PermissionDefault.OP),
            Permission("protonholograms.admin.delete", "Lets a player delete holograms with /ph delete.", PermissionDefault.OP),
            Permission("protonholograms.admin.edit", "Lets a player see and change a hologram's lines and pages with /ph edit, lines, addline, addpage, turn and the other line and page commands.", PermissionDefault.OP),
            Permission("protonholograms.admin.click", "Lets a player choose what a click on a hologram does, which can be a console command, with /ph addclick, clicks and removeclick.", PermissionDefault.OP),
            Permission("protonholograms.admin.move", "Lets a player move holograms with /ph move.", PermissionDefault.OP),
            Permission("protonholograms.admin.reload", "Lets a player reload the hologram files with /ph reload.", PermissionDefault.OP),
            Permission("protonholograms.admin.look", "Lets a player change how holograms face and look and who sees them with /ph facing, background, shadow, size, distance and permission.", PermissionDefault.OP),
            Permission("protonholograms.admin.import", "Lets a player bring holograms over from another plugin with /ph import.", PermissionDefault.OP),
            Permission("protonholograms.hide", "Lets a player hide all holograms for themselves with /ph hide and bring them back with /ph show.", PermissionDefault.TRUE),
        )
    }
}
