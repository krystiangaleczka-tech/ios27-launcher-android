package pl.hibanax.luma

// Persist enum names, never their positions in the picker. Match exact package names so
// e.g. a third-party app with "phone" or "mail" in its name keeps its own identity.
enum class Emblem(val label: String, vararg val packages: String) {
    Phone(
        "Telefon",
        "com.samsung.android.dialer",
        "com.google.android.dialer",
        "com.android.dialer",
    ),
    Browser(
        "Internet",
        "com.sec.android.app.sbrowser",
        "com.sec.android.app.sbrowser.beta",
        "com.android.browser",
        "com.android.chrome",
    ),
    Messages(
        "Wiadomości",
        "com.samsung.android.messaging",
        "com.google.android.apps.messaging",
        "com.android.mms",
    ),
    Music("Muzyka", "com.sec.android.app.music", "com.android.music", "com.apple.android.music"),
    VideoCall("Rozmowy", "com.google.android.apps.tachyon"),
    Calendar(
        "Kalendarz",
        "com.samsung.android.calendar",
        "com.google.android.calendar",
        "com.android.calendar",
    ),
    Photos(
        "Zdjęcia",
        "com.sec.android.gallery3d",
        "com.google.android.apps.photos",
        "com.android.gallery3d",
    ),
    Camera(
        "Aparat",
        "com.sec.android.app.camera",
        "com.google.android.GoogleCamera",
        "com.android.camera2",
        "com.android.camera",
    ),
    Mail(
        "Poczta",
        "com.samsung.android.email.provider",
        "com.android.email",
        "com.google.android.gm",
    ),
    Notes("Notatki", "com.samsung.android.app.notes", "com.google.android.keep"),
    Tasks("Zadania", "com.samsung.android.app.reminder", "com.google.android.apps.tasks"),
    Clock(
        "Zegar",
        "com.sec.android.app.clockpackage",
        "com.google.android.deskclock",
        "com.android.deskclock",
    ),
    Books("Książki", "com.google.android.apps.books"),
    Weather("Pogoda", "com.sec.android.daemonapp", "com.google.android.apps.weather"),
    Files(
        "Pliki",
        "com.sec.android.app.myfiles",
        "com.google.android.apps.nbu.files",
        "com.google.android.documentsui",
        "com.android.documentsui",
    ),
    Store("Sklep", "com.android.vending", "com.sec.android.app.samsungapps"),
    Maps("Mapy", "com.google.android.apps.maps"),
    Health("Zdrowie", "com.sec.android.app.shealth", "com.google.android.apps.fitness"),
    Wallet("Portfel", "com.samsung.android.spay", "com.google.android.apps.walletnfcrel"),
    Settings("Ustawienia", "com.android.settings"),
    Contacts(
        "Kontakty",
        "com.samsung.android.app.contacts",
        "com.google.android.contacts",
        "com.android.contacts",
    ),
    Calculator(
        "Kalkulator",
        "com.sec.android.app.popupcalculator",
        "com.google.android.calculator",
        "com.android.calculator2",
    ),
    Recorder("Dyktafon", "com.sec.android.app.voicenote", "com.google.android.apps.recorder"),
    Video(
        "Wideo",
        "com.samsung.android.videolist",
        "com.samsung.android.video",
        "com.google.android.videos",
    );

    companion object {
        private val byPackage by lazy {
            buildMap { for (art in Emblem.entries) for (pkg in art.packages) put(pkg, art) }
        }

        fun match(pkg: String): Emblem? = byPackage[pkg]
    }
}

// Absence means automatic matching. An explicit null means keep the provider icon.
// Keys include the Android user serial and component, so profiles are isolated.
fun Look.emblem(key: String, pkg: String): Emblem? =
    if (!lumaIcons || style != Style.Normal) null
    else if (key in iconChoices) iconChoices[key] else Emblem.match(pkg)

fun Look.choose(key: String, art: Emblem?, automatic: Boolean = false): Look =
    copy(iconChoices = if (automatic) iconChoices - key else iconChoices + (key to art))
