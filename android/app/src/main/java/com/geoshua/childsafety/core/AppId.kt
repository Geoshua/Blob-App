package com.geoshua.childsafety.core

/**
 * Chat apps the capture layer listens to. Anything else is ignored at the door.
 * Keep in sync with res/xml/accessibility_service_config.xml (AllowlistSyncTest checks it).
 */
enum class AppId(val packages: List<String>) {
    WHATSAPP(listOf("com.whatsapp")),
    INSTAGRAM(listOf("com.instagram.android")),
    SNAPCHAT(listOf("com.snapchat.android")),
    DISCORD(listOf("com.discord")),
    TELEGRAM(listOf("org.telegram.messenger")),
    TIKTOK(listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")),
    GOOGLE_MESSAGES(listOf("com.google.android.apps.messaging"));

    companion object {
        private val byPackage: Map<String, AppId> =
            entries.flatMap { app -> app.packages.map { it to app } }.toMap()

        fun fromPackage(packageName: String?): AppId? = byPackage[packageName]

        val allPackages: Set<String> get() = byPackage.keys
    }
}
