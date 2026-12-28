package br.speedrunner.learning;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Memória persistente: estratégias, experiências, conhecimentos e estatísticas. */
public class LearningMemory {
    public static final int VERSION = 1;
    static final int MAX_EXPERIENCES = 400, MAX_HISTORY = 100;

    public static class Strategy {
        public int tries, successes, failures, lastGame;
        public double value;
    }

    public static class Experience {
        public int count, lastGame;
        public double reward;
        public String details = "";
    }

    public static class Knowledge {
        public int evidence, lastGame;
        public String text = "";
    }

    public final Map<String, Strategy> strategies = new TreeMap<>();
    public final LinkedHashMap<String, Experience> experiences = new LinkedHashMap<>();
    public final LinkedHashMap<String, Knowledge> knowledge = new LinkedHashMap<>();
    public final Map<String, Double> stats = new TreeMap<>();
    public final List<String> history = new ArrayList<>();
    private boolean dirty, readOnly;

    public double stat(String key) {
        return stats.getOrDefault(key, 0.0);
    }

    public void add(String key, double amount) {
        stats.merge(key, amount, Double::sum);
        dirty = true;
    }

    public void touch() {
        dirty = true;
    }

    public boolean dirty() {
        return dirty;
    }

    /** Experiências iguais são agrupadas; as mais antigas saem quando enche. */
    public void experience(String signature, double reward, String details) {
        Experience e = experiences.remove(signature);
        if (e == null) e = new Experience();
        e.count++;
        e.reward += reward;
        e.lastGame = (int) stat("games");
        e.details = details;
        experiences.put(signature, e);
        while (experiences.size() > MAX_EXPERIENCES) experiences.remove(experiences.keySet().iterator().next());
        dirty = true;
    }

    public void learn(String id, String text) {
        Knowledge k = knowledge.remove(id);
        if (k == null) k = new Knowledge();
        k.evidence++;
        k.lastGame = (int) stat("games");
        k.text = text;
        knowledge.put(id, k);
        dirty = true;
    }

    public void forget(String id) {
        if (knowledge.remove(id) != null) dirty = true;
    }

    public void clear() {
        strategies.clear();
        experiences.clear();
        knowledge.clear();
        stats.clear();
        history.clear();
        readOnly = false;
        dirty = true;
    }

    // ---------------- disco ----------------

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "");
    }

    private static String unesc(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                out.append(n == 't' ? '\t' : n == 'n' ? '\n' : n);
            } else out.append(c);
        }
        return out.toString();
    }

    private static String line(Object... parts) {
        StringJoiner j = new StringJoiner("\t", "", "\n");
        for (Object p : parts) j.add(esc(String.valueOf(p)));
        return j.toString();
    }

    /** Texto completo (feito na thread do jogo); a gravação pode ser em outra. */
    public String serialize() {
        StringBuilder b = new StringBuilder(line("SPEEDRUNNER-MEMORY", VERSION));
        stats.forEach((k, v) -> b.append(line("STAT", k, v)));
        strategies.forEach((k, s) -> b.append(line("STRAT", k, s.tries, s.successes, s.failures, s.value, s.lastGame)));
        experiences.forEach((k, e) -> b.append(line("EXP", k, e.count, e.reward, e.lastGame, e.details)));
        knowledge.forEach((k, n) -> b.append(line("KNOW", k, n.evidence, n.lastGame, n.text)));
        history.forEach(h -> b.append(line("HIST", h)));
        b.append(line("END"));
        return b.toString();
    }

    /** Devolve o texto a gravar, ou null se não há o que salvar. */
    public String takeSnapshot() {
        if (!dirty || readOnly) return null;
        dirty = false;
        return serialize();
    }

    public static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(tmp, content.getBytes(StandardCharsets.UTF_8));
        if (Files.exists(file) && complete(file))
            Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static boolean complete(Path file) {
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            return !lines.isEmpty() && lines.get(lines.size() - 1).equals("END");
        } catch (IOException e) {
            return false;
        }
    }

    /** Carrega o arquivo; se estiver truncado ou corrompido, usa a cópia .bak. */
    public static LearningMemory load(Path file) {
        for (Path p : new Path[]{file, file.resolveSibling(file.getFileName() + ".bak")}) {
            if (!Files.exists(p) || !complete(p)) continue;
            try {
                LearningMemory m = new LearningMemory();
                m.parse(Files.readAllLines(p, StandardCharsets.UTF_8));
                return m;
            } catch (IOException | RuntimeException e) {
                System.err.println("[speedrunnerai] memória ilegível em " + p + ": " + e);
            }
        }
        LearningMemory m = new LearningMemory();
        if (Files.exists(file)) // não sobrescreve um arquivo que não conseguiu ler
            m.readOnly = true;
        return m;
    }

    private void parse(List<String> lines) {
        for (String raw : lines) {
            String[] p = raw.split("\t", -1);
            for (int i = 0; i < p.length; i++) p[i] = unesc(p[i]);
            switch (p[0]) {
                case "SPEEDRUNNER-MEMORY":
                    if (Integer.parseInt(p[1]) > VERSION) readOnly = true; // versão mais nova: só leitura
                    break;
                case "STAT":
                    stats.put(p[1], Double.parseDouble(p[2]));
                    break;
                case "STRAT": {
                    Strategy s = new Strategy();
                    s.tries = Integer.parseInt(p[2]);
                    s.successes = Integer.parseInt(p[3]);
                    s.failures = Integer.parseInt(p[4]);
                    s.value = Double.parseDouble(p[5]);
                    s.lastGame = Integer.parseInt(p[6]);
                    strategies.put(p[1], s);
                    break;
                }
                case "EXP": {
                    Experience e = new Experience();
                    e.count = Integer.parseInt(p[2]);
                    e.reward = Double.parseDouble(p[3]);
                    e.lastGame = Integer.parseInt(p[4]);
                    e.details = p[5];
                    experiences.put(p[1], e);
                    break;
                }
                case "KNOW": {
                    Knowledge k = new Knowledge();
                    k.evidence = Integer.parseInt(p[2]);
                    k.lastGame = Integer.parseInt(p[3]);
                    k.text = p[4];
                    knowledge.put(p[1], k);
                    break;
                }
                case "HIST":
                    history.add(p[1]);
                    break;
                default:
            }
        }
    }
}
