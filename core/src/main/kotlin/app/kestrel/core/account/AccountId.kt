package app.kestrel.core.account

import java.math.BigInteger

/**
 * ACC1 (owner 2026-12-27: several accounts of one website signed in at the same time): the id of one added account. It is the engine's session context (`GeckoSessionSettings.contextId`): every tab opened with it shares one
 * separate set of cookies, storage, cache and permissions. Random, so it says nothing about the site or the name, and never used twice. The first account of every site has NO id (null): the logins that were always there.
 */
object AccountId {
    const val LENGTH = 12
    private const val HEX = "0123456789abcdef"

    /** a-f first: the engine turns the text into a number and back, a letter in front keeps every id the same length there. */
    fun make(rnd: java.util.Random): String {
        val b = StringBuilder(LENGTH)
        b.append(HEX[10 + rnd.nextInt(6)])
        while (b.length < LENGTH) b.append(HEX[rnd.nextInt(16)])
        return b.toString()
    }

    fun valid(id: String?): Boolean = id != null && id.length == LENGTH && id[0] in 'a'..'f' && id.all { it in '0'..'9' || it in 'a'..'f' }

    /** What the engine calls this account inside (`OriginAttributes.geckoViewSessionContextId`): the same rule as GeckoView's `StorageController.createSafeSessionContextId`. */
    fun engineContext(id: String): String = "gvctx" + BigInteger(id.toByteArray(Charsets.US_ASCII)).toString(16)
}
