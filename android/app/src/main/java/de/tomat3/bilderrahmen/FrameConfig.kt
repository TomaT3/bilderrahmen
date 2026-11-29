package de.tomat3.bilderrahmen

/** Zugangsdaten des Rahmens; werden einmalig per ADB gesetzt (siehe ConfigReceiver). */
data class FrameConfig(val baseUrl: String, val deviceId: String, val password: String) {

    /** URL des Tagesbilds, z. B. https://rahmen.example.org/frame/oma-opa/image.jpg */
    val imageUrl: String get() = "${baseUrl.trimEnd('/')}/frame/$deviceId/image.jpg"

    override fun toString(): String = "FrameConfig(baseUrl=$baseUrl, deviceId=$deviceId, password=***)"

    companion object {
        private val ID = Regex("^[a-z0-9][a-z0-9-]{0,31}$")
        const val MIN_PASSWORD = 16

        /** Prüft die Eingaben; liefert die Konfiguration oder wirft IllegalArgumentException mit Klartext. */
        fun create(baseUrl: String?, deviceId: String?, password: String?): FrameConfig {
            val url = baseUrl?.trim().orEmpty()
            require(url.startsWith("https://") && url.length > "https://".length && !url.contains(' ')) {
                "url muss mit https:// beginnen"
            }
            val id = deviceId?.trim().orEmpty()
            require(ID.matches(id)) { "id darf nur a-z, 0-9 und - enthalten" }
            val pw = password.orEmpty()
            require(pw.length >= MIN_PASSWORD) { "password muss mindestens $MIN_PASSWORD Zeichen haben" }
            return FrameConfig(url, id, pw)
        }
    }
}
