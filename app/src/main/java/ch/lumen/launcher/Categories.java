package ch.lumen.launcher;

import java.util.Locale;

/** Ordnet Apps einer Kategorie zu: bekannte Paketnamen zuerst, dann was die App Android selbst meldet. */
final class Categories {
    static final int CHAT = 0, SMART_HOME = 1, WORK = 2, TRAVEL = 3, MEDIA = 4, PHOTO = 5, NEWS = 6,
            MONEY = 7, GAMES = 8, TOOLS = 9, OTHER = 10;
    static final String[] NAMES = {"Kommunikation", "Smart Home", "Arbeit", "Karten und Reisen", "Musik und Video",
            "Fotos", "News und Lesen", "Geld und Einkauf", "Spiele", "Werkzeuge", "Weitere"};

    /** Kategorie, dann Teile von Paketnamen. Reihenfolge zählt: der erste Treffer gewinnt. */
    private static final Object[][] HINTS = {
            {SMART_HOME, "homeassistant", "tuya", "smartlife", "philips.lighting", "shelly", "sonos", "ikea.tradfri",
                    "chromecast.app", "smartthings", "netatmo", "tado", "esphome", "aqara", "homeconnect", "roborock",
                    "ecovacs", "irobot", "dreame"},
            {CHAT, "whatsapp", "telegram", "securesms", "threema", "viber", "messaging", "messenger", "discord",
                    "facebook.orca", "android.gm", "outlook", "mail", "contacts", "dialer", "snapchat", "wire.",
                    "element.android", "tachyon"},
            {MEDIA, "youtube", "spotify", "netflix", "music", "deezer", "vlc", "jellyfin", "plex", "radio", "podcast",
                    "zattoo", "srgssr.play", "disney", "twitch", "navidrome", "symfonium", "amazon.avod"},
            {TRAVEL, "comaps", "organicmaps", "osmand", "apps.maps", "waze", "sbb.mobile", "booking", "airbnb", "uber",
                    "parking", "swisstopo", "komoot", "routenplaner"},
            {MONEY, "twint", "bank", "paypal", "wallet", "revolut", "migros", "coop", "digitec", "galaxus", "ricardo",
                    "tutti", "aliexpress", "ebay", "amazon.mshop", "zalando", "lidl", "aldi", "postfinance", "raiffeisen"},
            {PHOTO, "camera", "photos", "gallery", "snapseed", "lightroom", "instagram"},
            {WORK, "office", "teams", "docs", "sheets", "slides", "calendar", "slack", "notion", "zoom", "drive",
                    "todoist", "excel", "word", "pdf", "keep"},
            {NEWS, "news", "20min", "srf", "reddit", "chrome", "firefox", "browser", "kindle", "wikipedia"},
            {TOOLS, "settings", "calculator", "deskclock", "files", "filemanager", "vending", "fdroid", "termux",
                    "tailscale", "proxmox", "bitwarden", "keepass", "authenticator", "recorder", "ch.lumen", "terminal"},
    };

    private Categories() {
    }

    /** {@code system} ist ApplicationInfo.category (-1 = keine Angabe). */
    static int of(String pkg, int system) {
        if (system == 0) return GAMES; // CATEGORY_GAME: verlässlich, geht vor Namens-Treffern
        String p = pkg.toLowerCase(Locale.ROOT);
        for (Object[] row : HINTS) {
            for (int i = 1; i < row.length; i++) if (p.contains((String) row[i])) return (Integer) row[0];
        }
        switch (system) {
            case 1: // AUDIO
            case 2: // VIDEO
                return MEDIA;
            case 3: // IMAGE
                return PHOTO;
            case 4: // SOCIAL
                return CHAT;
            case 5: // NEWS
                return NEWS;
            case 6: // MAPS
                return TRAVEL;
            case 7: // PRODUCTIVITY
                return WORK;
            case 8: // ACCESSIBILITY
                return TOOLS;
            default:
                return OTHER;
        }
    }
}
