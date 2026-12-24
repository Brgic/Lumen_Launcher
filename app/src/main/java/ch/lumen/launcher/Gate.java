package ch.lumen.launcher;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import android.widget.Toast;

/**
 * Fingerabdruck (oder PIN) über Android. Gesperrte Apps bleiben danach offen, bis der Bildschirm ausgeht.
 * Der Zustand liegt nur im Arbeitsspeicher: Nach einem Neustart ist alles wieder zu.
 */
final class Gate {
    private static boolean open, watching, asking;

    private Gate() {
    }

    static boolean isOpen() {
        return open;
    }

    /** Ohne Bildschirmsperre gäbe es nichts zum Prüfen. */
    static boolean available(Context c) {
        if (c.getSystemService(KeyguardManager.class).isDeviceSecure()) return true;
        Toast.makeText(c, "Richte zuerst in Android eine Bildschirmsperre ein", Toast.LENGTH_LONG).show();
        return false;
    }

    static void unlessOpen(Activity a, String title, Runnable ok) {
        if (open) ok.run();
        else ask(a, title, ok);
    }

    @SuppressWarnings("deprecation")
    static void ask(Activity a, String title, Runnable ok) {
        if (asking || !available(a)) return;
        BiometricPrompt.Builder b = new BiometricPrompt.Builder(a).setTitle(title).setConfirmationRequired(false);
        if (Build.VERSION.SDK_INT >= 30) {
            b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK
                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
        } else {
            b.setDeviceCredentialAllowed(true);
        }
        asking = true;
        try {
            b.build().authenticate(new CancellationSignal(), a.getMainExecutor(),
                    new BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) {
                            asking = false;
                            watch(a.getApplicationContext());
                            open = true;
                            if (!a.isDestroyed()) ok.run();
                        }

                        @Override
                        public void onAuthenticationError(int code, CharSequence text) {
                            asking = false;
                            boolean quiet = code == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED
                                    || code == BiometricPrompt.BIOMETRIC_ERROR_CANCELED;
                            if (!quiet) Toast.makeText(a, text, Toast.LENGTH_SHORT).show();
                        }
                    });
        } catch (RuntimeException e) {
            asking = false;
            Toast.makeText(a, "Entsperren gerade nicht möglich", Toast.LENGTH_SHORT).show();
        }
    }

    private static void watch(Context app) {
        if (watching) return;
        watching = true;
        app.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                open = false;
            }
        }, new IntentFilter(Intent.ACTION_SCREEN_OFF)); // geschützte System-Meldung
    }
}
