package me.gimenez.util;

public class Utility {
    public static final int CANCEL_WINDOW = getEnvOrDefault("CANCEL_WINDOW", 120);
    public static final int CONFIRM_WINDOW = getEnvOrDefault("CONFIRM_WINDOW", 60);

    public static String getEnvOrDefault(String key, String defaultValue) {
        String valor = System.getenv(key);
        return (valor != null && !valor.isBlank()) ? valor : defaultValue;
    }

    public static int getEnvOrDefault(String key, int defaultValue) {
        String valor = System.getenv(key);
        if (valor == null || valor.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(valor.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
