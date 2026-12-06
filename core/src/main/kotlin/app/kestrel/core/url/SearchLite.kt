package app.kestrel.core.url

/**
 * DX1b (owner 2026-12-06: "Look at the latest diagnostics i sent and see if anything can be improved or made faster"; research/DIAG_2026-12-06.md section 2).
 *
 * Google's results page is 29 % of the owner's page loads. It paints in about 0.7 s and then keeps the tablet's page thread busy for about 10 s (the page's own scripts, 3,000 to 4,200 DOM nodes);
 * no engine setting moved that. Google's "Web" results view (`udm=14`: links only, no AI overview, answer boxes or carousels) is a much lighter page. This is an OPT-IN switch (Settings > Search,
 * default OFF) so the diagnostics' A/B can measure it before anyone makes it the default. The search stays Google; only the view of its results changes.
 *
 * Pure so it can be tested: [template] is applied where the app picks the search template, so every way of searching (address bar, a web-search intent, a selected text) gets the same rule.
 */
object SearchLite {
    /** Google's own query parameter for the "Web" results view. */
    const val GOOGLE_WEB_PARAM = "udm=14"

    /**
     * The search template to use. [engineId] is the id of the chosen engine (`Prefs.ENGINES`), [template] its template with `%s` for the query, [on] the switch.
     * Only the Google engine changes; a template that already carries a `udm=` choice is left alone; the switch off returns [template] untouched.
     */
    @JvmStatic
    fun template(engineId: String, template: String, on: Boolean): String {
        if (!on || engineId != "google") return template
        if (template.contains("udm=")) return template
        return template + (if (template.contains('?')) "&" else "?") + GOOGLE_WEB_PARAM
    }
}
