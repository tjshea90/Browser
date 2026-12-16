package app.kestrel.core.shield

/**
 * CF2 (2026-12-16, research/CF2_CLOUDFLARE_CHECKS.md): Firefox's fingerprinting protection (FPP, Settings > Block fingerprinting, and always in private tabs) adds noise to what a page draws
 * on a canvas and evens out other hardware details. Cloudflare's human check (Turnstile, the frame from challenges.cloudflare.com that every "Just a moment..." page and every widget loads)
 * reads exactly those details in 2026, and a canvas with noise in it reads as a faked browser: the check then takes much longer, asks again, or never passes.
 *
 * The narrow way out is the engine's own per-site setting `privacy.fingerprintingProtection.granularOverrides`: FPP stays on for every site and every other frame, and is switched off ONLY
 * inside frames from cloudflare.com, on any site ("*" as the page, cloudflare.com as the frame). Domains are base domains (eTLD+1), so challenges.cloudflare.com is covered.
 * Trade-off: Cloudflare's check frame sees this tablet's real canvas and hardware details. It is the site's own security vendor, the site's traffic already goes through Cloudflare, and
 * the frame is the check itself; ads and trackers are still blocked by Kestrel's lists and Firefox's tracking protection. Nothing changes for the site's own page or for any other frame.
 *
 * The same value goes into the BASELINE pref too ([BASELINE_PREF]): with Settings > Block fingerprinting off, Firefox still applies its baseline protection in normal tabs (on Android that
 * includes canvas noise), and it reads the exceptions for that from the baseline pref only (fresh review 2026-12-16, checked against Firefox's FingerprintingWebCompatService).
 *
 * The value is JSON for the engine: a JSON parse error drops the whole pref, an entry that fails the engine's format check is skipped on its own, so ChallengeFppTest holds every entry to
 * the engine's own patterns. It is set on the default branch at start (GeckoEngine.applyChallengeFpp) because the config file grammar (gecko-prefs.txt) cannot carry a string with quotes.
 */
object ChallengeFpp {
    const val PREF = "privacy.fingerprintingProtection.granularOverrides"
    const val BASELINE_PREF = "privacy.baselineFingerprintingProtection.granularOverrides"

    /** Base domains whose frames run a human check and must see an unmodified browser (third-party frames only: their own pages keep FPP). */
    val CHECK_FRAME_DOMAINS: List<String> = listOf("cloudflare.com")

    /** "-AllTargets": every FPP target off in that frame (canvas noise, the spoofed hardware details, fonts ...): Turnstile checks more than the canvas, and one target left on fails it as well. */
    const val OVERRIDES = "-AllTargets"

    /** The pref value: `[{"firstPartyDomain":"*","thirdPartyDomain":"cloudflare.com","overrides":"-AllTargets"}]`. */
    fun value(): String = CHECK_FRAME_DOMAINS.joinToString(",", "[", "]") { d ->
        "{\"firstPartyDomain\":\"*\",\"thirdPartyDomain\":\"$d\",\"overrides\":\"$OVERRIDES\"}"
    }
}
