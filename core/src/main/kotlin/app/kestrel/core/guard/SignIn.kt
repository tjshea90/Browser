package app.kestrel.core.guard

/**
 * LDR2 (research/LDR2_DIAG_REVIEW_2026-12-29.md): what a sign-in or payment page's address looks like, for both walls of the guard. The owner's own diagnostics of five weeks: the forced-redirect wall ([JumpGuard]) stopped
 * "Continue with ..." buttons (a page sends its own tab to the sign-in site, and the sign-in site sends it back) as if they were ad jumps, and the new-window wall ([PopupGuard]) knew only 18 sign-in sites by name. About
 * half of those pages were opened by hand through the small icon, which opens them in a NEW tab, where a sign-in often cannot finish.
 *
 * KEEP EQUAL to guard-main.js (`LOGIN`, `ASKS`, `MAIL`; SignInTest reads that file and compares). BrowserActivity asks the block lists as well (judgeJump, judgePopup): a host they name as an ad host is never one of these,
 * whatever its address says; only the hosts known by name ([PopupGuard.isAuthHost]) are not asked about for a new window, as before.
 */
object SignIn {
    /** A host that says what it is: one of its labels, in front of a site's own name, is a sign-in or payment word (login.site.com, accounts.site.com, checkout.site.co.uk; never site-login.com or login.com). */
    const val LOGIN_SOURCE = "^([^.]+\\.)*(accounts?|login|logon|signin|sign-in|signon|auth|oauth2?|sso|idp|identity|checkout|pay|payments?|billing)(\\.[^.]+){2,}$"

    /** An address that IS a sign-in request, whatever the host is called: the parameters of OAuth ("this app asks, answer there") or of SAML, or the sign-in address of the two services small sites use most (Supabase, Firebase). */
    const val ASKS_SOURCE = "^https:\\/\\/([^\\/?#]+\\/(auth\\/v1\\/authorize|__\\/auth\\/handler)\\?|[^?#]+\\?([^#]*&)?(client_id=[^#]*&(redirect_uri|response_type)=|(redirect_uri|response_type)=[^#]*&client_id=|SAMLRequest=))"

    /** Mail on the web: a link in a letter is opened by the mail site's own script (window.open, not the link itself), so the wall never saw a tap on "exactly this link". */
    const val MAIL_SOURCE = "^(mail\\.google\\.com|outlook\\.(live|office|office365)\\.com|outlook\\.cloud\\.microsoft|mail\\.yahoo\\.com|mail\\.aol\\.com|mail\\.proton\\.me|app\\.fastmail\\.com|mail\\.zoho\\.com|www\\.icloud\\.com)$"

    /** Only the beginning of an address is read: a page can make one of any length, and [ASKS] takes time that grows with the square of it. */
    const val READ = 4096

    private val LOGIN = Regex(LOGIN_SOURCE)
    private val ASKS = Regex(ASKS_SOURCE)
    private val MAIL = Regex(MAIL_SOURCE)

    /** Is this the address of a sign-in or payment page? [host] is the host of [uri], lower case. */
    fun isPage(uri: String, host: String): Boolean = PopupGuard.isAuthHost(host) || LOGIN.containsMatchIn(host) || ASKS.containsMatchIn(uri.take(READ))

    fun isMail(host: String): Boolean = MAIL.containsMatchIn(host)
}
