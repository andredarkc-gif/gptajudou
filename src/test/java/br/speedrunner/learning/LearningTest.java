package br.speedrunner.learning;

import java.nio.file.*;
import java.util.*;

/** Testes sem Minecraft: rodam com "gradle learningTest". */
public class LearningTest {
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError("FALHOU: " + name);
        System.out.println("ok  " + name);
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("srai");
        Path file = dir.resolve("memoria.tsv");
        Rewards rewards = Rewards.load(dir.resolve("recompensas.properties"));
        check(Files.exists(dir.resolve("recompensas.properties")), "recompensas configuráveis criadas");

        Learner a = new Learner(new LearningMemory(), rewards, 1);
        a.startGame();
        Set<String> none = new HashSet<>();
        check(a.choose(Goal.IRON, "c", none).equals("NEAREST"), "sem experiência usa o comportamento programado");
        for (int i = 0; i < 3; i++) a.report(Goal.IRON, "c", "NEAREST", false, -6, "tempo\tesgotado", "linha 1\nlinha 2", null);
        check(!a.choose(Goal.IRON, "c", none).equals("NEAREST"), "estratégia que falha é abandonada");
        check(a.stateOf(Goal.IRON, "NEAREST").equals("ineficiente"), "estado da estratégia ineficiente");
        for (int i = 0; i < 6; i++) a.report(Goal.IRON, "c", "DEEP", true, 14, "ok", "x", null);
        check(a.choose(Goal.IRON, "c", none).equals("DEEP"), "estratégia que funciona passa a ser preferida");
        check(a.choose(Goal.IRON, "outro", none).equals("DEEP"), "conhecimento vale para contexto parecido");
        check(a.memory.experiences.size() == 2, "experiências repetidas são agrupadas");

        a.death("mob", 3, 0, 0, true, "morreu");
        check(!a.knows(Learner.LOW_FOOD), "uma experiência isolada não vira regra");
        a.death("mob", 3, 0, 0, true, "morreu de novo");
        check(a.knows(Learner.LOW_FOOD) && a.knows(Learner.NO_ARMOR), "experiência repetida vira regra");
        a.endGame("morte");

        LearningMemory.write(file, a.memory.takeSnapshot());
        Learner b = new Learner(LearningMemory.load(file), rewards, 2);
        check(b.memory.serialize().equals(a.memory.serialize()), "memória sobrevive ao reinício");
        b.startGame();
        check(b.choose(Goal.IRON, "c", none).equals("DEEP"), "partida seguinte usa o aprendizado");
        check(b.knows(Learner.LOW_FOOD), "conhecimento continua disponível");

        b.memory.add("x", 1);
        LearningMemory.write(file, b.memory.takeSnapshot());
        Files.write(file, "SPEEDRUNNER-MEMORY\t1\nSTAT\tga".getBytes("UTF-8"));
        check(LearningMemory.load(file).stat("games") >= 1, "arquivo truncado recupera o backup");

        int[] items = {0};
        TaskTracker t = new TaskTracker(() -> b, () -> "teste");
        String first = t.work(Goal.WOOD, "c", () -> items[0]);
        for (int i = 0; i < Goal.WOOD.budgetTicks; i++) t.work(Goal.WOOD, "c", () -> items[0]);
        check(!t.strategy().equals(first), "tarefa sem progresso troca de estratégia");
        double before = b.memory.stat("tasksOk");
        for (int i = 0; i < 100; i++) t.work(Goal.WOOD, "c", () -> items[0]);
        t.close("fim", null);
        check(b.memory.stat("tasksOk") == before, "repetir ações sem ganho não dá recompensa");

        StagnationDetector d = new StagnationDetector();
        StagnationDetector.Kind k = StagnationDetector.Kind.NONE;
        for (int i = 0; i < 40 && k == StagnationDetector.Kind.NONE; i++) k = d.sample(i % 2, 64, 0, 5, false);
        check(k == StagnationDetector.Kind.OSCILLATING, "detecta vai e volta");
        d.reset();
        k = StagnationDetector.Kind.NONE;
        for (int i = 0; i < 80 && k == StagnationDetector.Kind.NONE; i++) k = d.sample(0, 64 + i % 2, 0, 5, false);
        check(k == StagnationDetector.Kind.STUCK, "detecta pulos no mesmo lugar");
        for (int i = 0; i < 100; i++) check2(d.sample(i, 64, 0, 5, false) != StagnationDetector.Kind.OSCILLATING);
        for (int i = 0; i < 100; i++) check2(d.sample(0, 64, 0, 5, true) == StagnationDetector.Kind.NONE);
        check(true, "andar e minerar não são falsos positivos");

        check(b.split("ferro", 300) == 0 && !b.behind("ferro", 200), "primeiro tempo vira recorde");
        check(b.behind("ferro", 301), "percebe que está atrasada");
        check(b.split("ferro", 250) == 300 && b.memory.stat("best.ferro") == 250, "recorde é melhorado");
        b.speedBonus(Goal.FLINT, 1000);
        check(b.speedBonus(Goal.FLINT, 500) > 0, "tarefa mais rápida ganha bônus");
        check(b.speedBonus(Goal.FLINT, 3000) < 0, "tarefa mais lenta perde pontos");
        LearningMemory.write(file, b.memory.takeSnapshot());
        check(LearningMemory.load(file).stat("best.ferro") == 250, "recorde sobrevive ao reinício");

        b.memory.clear();
        check(b.memory.strategies.isEmpty() && Files.exists(dir.resolve("recompensas.properties")),
                "limpar a memória preserva as configurações");

        long t0 = System.nanoTime();
        for (int i = 0; i < 20000; i++) a.choose(Goal.IRON, "c", none);
        System.out.println("20000 decisões em " + (System.nanoTime() - t0) / 1_000_000 + " ms");
        System.out.println("TODOS OS TESTES PASSARAM");
    }

    private static void check2(boolean ok) {
        if (!ok) throw new AssertionError("falso positivo do detector");
    }
}
