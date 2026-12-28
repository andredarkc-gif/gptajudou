package br.speedrunner;

import br.speedrunner.learning.*;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.*;
import java.util.concurrent.*;

/** Dono da memória: carrega de config/speedrunnerai e grava fora da thread do jogo. */
public final class SpeedrunnerBrain {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "speedrunnerai-memoria");
        t.setDaemon(true);
        return t;
    });
    private static Learner learner;
    private static String profile = "padrao";

    private static Path dir() {
        return FMLPaths.CONFIGDIR.get().resolve("speedrunnerai");
    }

    public static Path file() {
        return dir().resolve("memoria-" + profile + ".tsv");
    }

    public static Learner learner() {
        if (learner == null) {
            learner = new Learner(LearningMemory.load(file()),
                    Rewards.load(dir().resolve("recompensas.properties")), System.nanoTime());
        }
        return learner;
    }

    public static void save() {
        if (learner == null) return;
        String content = learner.memory.takeSnapshot();
        if (content == null) return;
        Path target = file();
        IO.execute(() -> {
            try {
                LearningMemory.write(target, content);
            } catch (IOException e) {
                System.err.println("[speedrunnerai] não salvou a memória: " + e);
            }
        });
    }

    /** Salva e espera a gravação terminar (fim de partida ou do servidor). */
    public static void flush() {
        save();
        try {
            IO.submit(() -> { }).get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            System.err.println("[speedrunnerai] gravação pendente: " + e);
        }
    }

    public static void useProfile(String name) {
        flush();
        profile = name;
        learner = null;
    }
}
