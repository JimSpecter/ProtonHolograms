package com.protonholograms.display

import com.github.retrooper.packetevents.protocol.item.ItemStack
import java.util.Base64
import java.util.concurrent.TimeUnit

abstract class Heads<S : Any> {

    private class Head(@Volatile var item: ItemStack, @Volatile var texture: String?, val asked: Long)

    private val heads = object : LinkedHashMap<String, Head>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Head>) = size > MOST
    }

    protected abstract fun online(name: String): S?

    protected abstract fun given(owner: String): S

    protected abstract fun lookUp(owner: String, start: S, done: (S) -> Unit)

    protected abstract fun texture(skin: S): String?

    protected abstract fun skull(skin: S): ItemStack

    fun item(owner: String): ItemStack {
        if (!name.matches(owner) && !uuid.matches(owner) && !isTexture(owner)) {
            throw IllegalArgumentException("a head is a player name, a player id or a skin texture")
        }
        val online = if (name.matches(owner)) online(owner) else null
        val texture = online?.let(::texture)
        val now = System.nanoTime()
        synchronized(heads) {
            val known = heads[owner]
            if (known != null && (texture == null || texture == known.texture)) {
                if (texture != null || now - known.asked < TimeUnit.MINUTES.toNanos(if (known.texture == null) RETRY else REFRESH)) return known.item
            }
            if (online != null && texture != null) return Head(skull(online), texture, now).also { heads[owner] = it }.item
            val skin = given(owner)
            val head = Head(known?.item ?: skull(skin), known?.texture ?: texture(skin), now)
            heads[owner] = head
            if (!isTexture(owner)) {
                lookUp(owner, skin) { full ->
                    val found = texture(full)
                    if (found != null) {
                        head.item = skull(full)
                        head.texture = found
                    }
                }
            }
            return head.item
        }
    }

    protected fun isId(owner: String): Boolean = uuid.matches(owner)

    protected fun isTexture(owner: String): Boolean = owner.startsWith(TEXTURE)

    protected fun addressIn(texture: String): String = try {
        url.find(String(Base64.getDecoder().decode(texture), Charsets.UTF_8))!!.groupValues[1]
    } catch (e: RuntimeException) {
        throw IllegalArgumentException("the skin texture is not whole", e)
    }

    private companion object {
        const val MOST = 1000
        const val RETRY = 10L
        const val REFRESH = 720L
        const val TEXTURE = "eyJ"
        val name = Regex("[.A-Za-z0-9_]{1,17}")
        val uuid = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
        val url = Regex("\"url\"\\s*:\\s*\"(https?://textures\\.minecraft\\.net/[^\"]+)\"")
    }
}
