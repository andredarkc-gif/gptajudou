package br.speedrunner.learning;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;

/** Valores de recompensa e parâmetros, ajustáveis em recompensas.properties. */
public class Rewards {
    public double success = 10, perItem = 0.5, maxItemReward = 8, failure = -6, stagnation = -4, death = -25,
            perDamage = -0.5, perMinute = -0.5, win = 100;
    public double speed = 5, record = 8;
    public double alpha = 0.3, gamma = 0.2, exploration = 1.5, priorBonus = 2;

    public static Rewards load(Path file) {
        Rewards r = new Rewards();
        try {
            Properties p = new Properties();
            if (Files.exists(file)) {
                try (InputStream in = Files.newInputStream(file)) {
                    p.load(in);
                }
                for (java.lang.reflect.Field f : Rewards.class.getFields()) {
                    String v = p.getProperty(f.getName());
                    if (v != null) f.setDouble(r, Double.parseDouble(v.trim()));
                }
            } else {
                for (java.lang.reflect.Field f : Rewards.class.getFields())
                    p.setProperty(f.getName(), String.valueOf(f.getDouble(r)));
                Files.createDirectories(file.getParent());
                try (OutputStream out = Files.newOutputStream(file)) {
                    p.store(out, "Speedrunner AI: recompensas e aprendizado");
                }
            }
        } catch (IOException | IllegalAccessException | NumberFormatException e) {
            System.err.println("[speedrunnerai] recompensas padrão em uso: " + e);
        }
        return r;
    }
}
