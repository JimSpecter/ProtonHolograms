package com.protonholograms.display

import com.protonholograms.Console
import me.clip.placeholderapi.PlaceholderAPI
import org.bukkit.entity.Player
import java.util.concurrent.ConcurrentHashMap

object PlaceholderBridge {

    private val reported = ConcurrentHashMap.newKeySet<String>()

    fun value(player: Player, placeholder: String): String =
        guarded(placeholder, Console::error) { PlaceholderAPI.setPlaceholders(player, placeholder) }

    fun guarded(placeholder: String, report: (String) -> Unit, resolve: () -> String): String = try {
        resolve()
    } catch (e: Exception) {
        failed(placeholder, report, e)
    } catch (e: LinkageError) {
        failed(placeholder, report, e)
    }

    private fun failed(placeholder: String, report: (String) -> Unit, error: Throwable): String {
        if (reported.add(placeholder)) report("The placeholder $placeholder failed, so holograms show it as typed: $error")
        return placeholder
    }
}
