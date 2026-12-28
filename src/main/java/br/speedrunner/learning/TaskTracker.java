package br.speedrunner.learning;

import java.util.*;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Acompanha a tarefa em andamento e a avalia pelo progresso real. */
public class TaskTracker {
    private final Supplier<Learner> learner;
    private final Supplier<String> situation;
    private final Map<Goal, Set<String>> failedHere = new EnumMap<>(Goal.class);
    private Goal goal;
    private String strategy, context;
    private IntSupplier metric;
    private int start, activeTicks;
    private double damage;

    public TaskTracker(Supplier<Learner> learner, Supplier<String> situation) {
        this.learner = learner;
        this.situation = situation;
    }

    public Goal goal() {
        return goal;
    }

    public String strategy() {
        return strategy;
    }

    /** Chamado a cada tick em que a IA trabalha no objetivo; devolve a estratégia a usar. */
    public String work(Goal g, String ctx, IntSupplier progress) {
        if (goal != g) {
            close("objetivo mudou", ctx);
            begin(g, ctx, progress);
        } else if (++activeTicks >= g.budgetTicks) {
            boolean gained = metric.getAsInt() > start;
            finish(gained, gained ? "parcial" : "tempo esgotado", gained ? ctx : null);
            begin(g, ctx, progress);
        }
        return strategy;
    }

    private void begin(Goal g, String ctx, IntSupplier progress) {
        goal = g;
        context = ctx;
        metric = progress;
        start = progress.getAsInt();
        activeTicks = 0;
        damage = 0;
        Set<String> excluded = failedHere.computeIfAbsent(g, x -> new HashSet<>());
        if (excluded.size() >= g.strategies.length) excluded.clear(); // tudo falhou: tenta de novo
        strategy = learner.get().choose(g, ctx, excluded);
    }

    /** Encerra quando o objetivo sai de cena: só conta se houve progresso ou tempo gasto de verdade. */
    public void close(String cause, String nextContext) {
        if (goal == null) return;
        if (metric.getAsInt() > start) finish(true, cause, null);
        else if (activeTicks > 600) finish(false, cause, null);
        else goal = null; // troca rápida de objetivo não ensina nada
    }

    public void damage(double amount) {
        if (goal != null) damage += amount;
    }

    /** Fim explícito (combate, estagnação). */
    public void finish(boolean success, String cause, String nextContext) {
        if (goal == null) return;
        Learner l = learner.get();
        Rewards r = l.rewards;
        int gain = Math.max(0, metric.getAsInt() - start);
        double reward = success ? r.success + Math.min(r.maxItemReward, gain * r.perItem)
                : "estagnação".equals(cause) ? r.stagnation : r.failure;
        if (success && gain > 0) reward += l.speedBonus(goal, activeTicks);
        reward += damage * r.perDamage + activeTicks / 1200.0 * r.perMinute;
        String details = goal.description + "; estratégia " + strategy + "; ganho " + gain + "; dano "
                + (int) damage + "; " + (activeTicks / 20) + "s; " + situation.get();
        l.report(goal, context, strategy, success, reward, cause, details, nextContext);
        Set<String> excluded = failedHere.computeIfAbsent(goal, x -> new HashSet<>());
        if (success) excluded.clear();
        else excluded.add(strategy);
        goal = null;
    }
}
