package br.speedrunner.learning;

import java.util.*;

/**
 * Q-learning tabular sobre opções (cada estratégia é uma ação demorada).
 * Estado = objetivo + contexto. Contextos pouco testados herdam a média geral do objetivo.
 */
public class Learner {
    private static final double SHRINK = 2;
    private static final String GENERAL = "*";

    public final LearningMemory memory;
    public final Rewards rewards;
    private final Random random;

    public Learner(LearningMemory memory, Rewards rewards, long seed) {
        this.memory = memory;
        this.rewards = rewards;
        this.random = new Random(seed);
    }

    private static String key(Goal g, String context, String strategy) {
        return g.name() + "|" + context + "|" + strategy;
    }

    private LearningMemory.Strategy entry(String key) {
        return memory.strategies.computeIfAbsent(key, k -> new LearningMemory.Strategy());
    }

    /** Valor estimado, sem bônus de exploração. */
    public double estimate(Goal g, String context, String strategy) {
        LearningMemory.Strategy own = memory.strategies.get(key(g, context, strategy));
        LearningMemory.Strategy all = memory.strategies.get(key(g, GENERAL, strategy));
        double general = all == null ? 0 : all.value;
        if (own == null) return general;
        return (own.tries * own.value + SHRINK * general) / (own.tries + SHRINK);
    }

    public String choose(Goal g, String context, Set<String> excluded) {
        double total = 0;
        for (String s : g.strategies) {
            LearningMemory.Strategy a = memory.strategies.get(key(g, GENERAL, s));
            if (a != null) total += a.tries;
        }
        String best = null;
        double bestScore = -Double.MAX_VALUE;
        for (String s : g.strategies) {
            if (excluded.contains(s)) continue;
            LearningMemory.Strategy a = memory.strategies.get(key(g, GENERAL, s));
            int tries = a == null ? 0 : a.tries;
            double score = estimate(g, context, s);
            // o programado começa na frente; alternativas só entram depois de haver evidência
            if (s.equals(g.strategies[0])) score += rewards.priorBonus;
            if (total > 0) score += rewards.exploration * Math.sqrt(Math.log(total + 1) / (tries + 1));
            score += random.nextDouble() * 0.01;
            if (score > bestScore) {
                bestScore = score;
                best = s;
            }
        }
        return best == null ? g.strategies[0] : best;
    }

    /** Atualiza o valor e registra a experiência. nextContext != null propaga o valor futuro. */
    public void report(Goal g, String context, String strategy, boolean success, double reward,
                       String cause, String details, String nextContext) {
        double future = 0;
        if (nextContext != null) {
            future = -Double.MAX_VALUE;
            for (String s : g.strategies) future = Math.max(future, estimate(g, nextContext, s));
        }
        for (String ctx : new String[]{context, GENERAL}) {
            LearningMemory.Strategy a = entry(key(g, ctx, strategy));
            // as primeiras tentativas pesam mais (média), depois taxa fixa para se readaptar
            double rate = Math.max(rewards.alpha, 1.0 / (a.tries + 1));
            a.value += rate * (reward + rewards.gamma * future - a.value);
            a.tries++;
            if (success) a.successes++;
            else a.failures++;
            a.lastGame = (int) memory.stat("games");
        }
        memory.add("reward", reward);
        memory.add(success ? "tasksOk" : "tasksFailed", 1);
        memory.add("gameReward", reward);
        memory.experience(g.name() + "|" + strategy + "|" + context + "|" + (success ? "ok" : "falha") + "|" + cause,
                reward, details);
        judge(g, strategy);
    }

    /** Só vira conhecimento depois de várias tentativas. */
    private void judge(Goal g, String strategy) {
        LearningMemory.Strategy a = memory.strategies.get(key(g, GENERAL, strategy));
        String id = "strategy:" + g.name() + ":" + strategy;
        if (a == null || a.tries < 3) return;
        double rate = (double) a.successes / a.tries;
        String numbers = " (" + a.successes + "/" + a.tries + ")";
        if (rate >= 0.6) memory.learn(id, strategy + " funciona para: " + g.description + numbers);
        else if (rate <= 0.25) memory.learn(id, "Evitar " + strategy + " para: " + g.description + numbers);
        else memory.learn(id, "Reavaliar " + strategy + " para: " + g.description + numbers);
    }

    public String stateOf(Goal g, String strategy) {
        LearningMemory.Strategy a = memory.strategies.get(key(g, GENERAL, strategy));
        if (a == null || a.tries == 0) return "não testada";
        if (memory.stat("games") - a.lastGame >= 5) return "reavaliar";
        if (a.tries < 3) return "em teste";
        double rate = (double) a.successes / a.tries;
        return rate >= 0.6 ? "comprovada" : rate <= 0.25 ? "ineficiente" : "reavaliar";
    }

    // ---------------- tempo ----------------

    /** Registra o tempo de um marco; devolve o recorde anterior (0 se não havia). */
    public double split(String id, int seconds) {
        double best = memory.stat("best." + id);
        if (best > 0) {
            double reward = seconds < best ? rewards.record
                    : -rewards.record * Math.min(1, (seconds - best) / best);
            memory.add("reward", reward);
            memory.add("gameReward", reward);
        }
        if (best <= 0 || seconds < best) memory.stats.put("best." + id, (double) Math.max(1, seconds));
        memory.touch();
        return best;
    }

    public boolean behind(String id, int seconds) {
        double best = memory.stat("best." + id);
        return best > 0 && seconds > best;
    }

    /** Bônus para quem conclui a tarefa mais rápido que a média das vezes anteriores. */
    public double speedBonus(Goal g, int ticks) {
        double average = memory.stat("time." + g), n = memory.stat("timeCount." + g);
        double bonus = n > 0 && average > 0
                ? rewards.speed * Math.max(-1, Math.min(1, (average - ticks) / average)) : 0;
        memory.stats.put("time." + g, (average * n + ticks) / (n + 1));
        memory.add("timeCount." + g, 1);
        return bonus;
    }

    // ---------------- lições de sobrevivência ----------------

    public static final String LOW_FOOD = "rule:food", LOW_HEALTH = "rule:health", NO_ARMOR = "rule:armor";

    /** Uma morte só vira regra quando a mesma condição aparece pelo menos duas vezes. */
    public void death(String cause, int food, int foodStock, int armor, boolean fighting, String details) {
        if (food < 10 || foodStock == 0) memory.learn(LOW_FOOD, "Levar mais comida: já morreu com pouca comida");
        if (fighting) memory.learn(LOW_HEALTH, "Fugir mais cedo: já morreu insistindo em lutar");
        if (armor < 8) memory.learn(NO_ARMOR, "Priorizar armadura: já morreu mal protegido");
        memory.experience("DEATH|" + cause, rewards.death, details);
        memory.add("deaths", 1);
        memory.add("reward", rewards.death);
        memory.add("gameReward", rewards.death);
    }

    public boolean knows(String rule) {
        LearningMemory.Knowledge k = memory.knowledge.get(rule);
        return k != null && k.evidence >= 2;
    }

    // ---------------- partidas ----------------

    public void startGame() {
        memory.add("games", 1);
        memory.stats.put("gameReward", 0.0);
        memory.stats.put("gameOkStart", memory.stat("tasksOk"));
        memory.stats.put("gameFailStart", memory.stat("tasksFailed"));
    }

    public void endGame(String result) {
        if ("vitória".equals(result)) {
            memory.add("wins", 1);
            memory.add("reward", rewards.win);
            memory.add("gameReward", rewards.win);
        }
        memory.history.add(String.format(Locale.ROOT, "partida %d: %s, recompensa %.0f, tarefas %d ok / %d falhas",
                (int) memory.stat("games"), result, memory.stat("gameReward"),
                (int) (memory.stat("tasksOk") - memory.stat("gameOkStart")),
                (int) (memory.stat("tasksFailed") - memory.stat("gameFailStart"))));
        while (memory.history.size() > LearningMemory.MAX_HISTORY) memory.history.remove(0);
        memory.touch();
    }
}
