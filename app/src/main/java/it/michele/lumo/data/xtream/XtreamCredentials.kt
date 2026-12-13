package it.michele.lumo.data.xtream

/** Dati di accesso. [toString] è oscurato: non devono mai finire nei log. */
data class XtreamCredentials(val server: String, val username: String, val password: String) {
    override fun toString() = "XtreamCredentials(•••)"
}
