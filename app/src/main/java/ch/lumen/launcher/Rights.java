package ch.lumen.launcher;

/** Gruppen heikler Berechtigungen. Reine Logik, ohne Android testbar. */
final class Rights {
    static final int CAMERA = 0, MIC = 1, LOCATION = 2, CONTACTS = 3, SMS = 4, CALLS = 5, CALENDAR = 6, MEDIA = 7,
            NOTIFICATIONS = 8, ACCESSIBILITY = 9;
    static final String[] NAMES = {"Kamera", "Mikrofon", "Standort", "Kontakte", "SMS", "Telefon und Anrufliste",
            "Kalender", "Fotos, Videos und Dateien", "Benachrichtigungen mitlesen", "Bedienungshilfe (volle Kontrolle)"};

    private static final String[][] PERMISSIONS = {
            {"CAMERA"},
            {"RECORD_AUDIO"},
            {"ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION"},
            {"READ_CONTACTS", "WRITE_CONTACTS"},
            {"READ_SMS", "RECEIVE_SMS", "SEND_SMS"},
            {"READ_CALL_LOG", "CALL_PHONE", "READ_PHONE_STATE", "READ_PHONE_NUMBERS", "ANSWER_PHONE_CALLS"},
            {"READ_CALENDAR", "WRITE_CALENDAR"},
            {"READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_AUDIO", "READ_MEDIA_VISUAL_USER_SELECTED",
                    "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE"},
            {}, {}};

    private Rights() {
    }

    /** Gruppe einer Berechtigung oder -1. */
    static int group(String permission) {
        String p = "android.permission.";
        if (permission == null || !permission.startsWith(p)) return -1;
        String s = permission.substring(p.length());
        for (int g = 0; g < PERMISSIONS.length; g++) for (String x : PERMISSIONS[g]) if (x.equals(s)) return g;
        return -1;
    }

    /** Kurze Einordnung für eine Gruppe, aus den erteilten Berechtigungen. "" = nichts Besonderes. */
    static String detail(int group, java.util.Collection<String> granted) {
        String p = "android.permission.";
        if (group == LOCATION) {
            String how = granted.contains(p + "ACCESS_FINE_LOCATION") ? "genau" : "ungefähr";
            return (granted.contains(p + "ACCESS_BACKGROUND_LOCATION") ? "Immer, auch im Hintergrund, " : "Nur bei Nutzung, ") + how;
        }
        if (group == MEDIA) {
            boolean all = granted.contains(p + "READ_MEDIA_IMAGES") || granted.contains(p + "READ_MEDIA_VIDEO")
                    || granted.contains(p + "READ_MEDIA_AUDIO") || granted.contains(p + "READ_EXTERNAL_STORAGE");
            if (!all && granted.contains(p + "READ_MEDIA_VISUAL_USER_SELECTED")) return "Nur ausgewählte";
        }
        return "";
    }

    /** Steht das Paket in einer Liste wie "a.b/.Dienst:c.d/c.d.Dienst"? */
    static boolean listed(String components, String pkg) {
        if (components == null) return false;
        for (String c : components.split(":")) if (c.startsWith(pkg + "/")) return true;
        return false;
    }
}
