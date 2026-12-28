package br.speedrunner.learning;

/** Subtarefas do speedrun. A primeira estratégia é o conhecimento já programado. */
public enum Goal {
    WOOD("Conseguir madeira", "nenhum", 2400, "NEAREST", "EXPOSED", "RELOCATE"),
    STONE("Minerar pedra", "picareta de madeira", 2400, "NEAREST", "EXPOSED", "DEEP", "RELOCATE"),
    IRON("Conseguir ferro", "picareta de pedra", 4800, "NEAREST", "EXPOSED", "DEEP", "RELOCATE"),
    FUEL("Conseguir combustível", "nenhum", 2400, "NEAREST", "EXPOSED", "RELOCATE"),
    FLINT("Conseguir sílex", "nenhum", 3600, "NEAREST", "EXPOSED", "RELOCATE"),
    GOLD("Conseguir ouro", "picareta de ferro", 2400, "NEAREST", "DEEP", "RELOCATE"),
    DIAMOND("Conseguir diamantes", "picareta de ferro", 7200, "DEEP", "NEAREST", "EXPOSED", "RELOCATE"),
    PORTAL("Montar o portal do Nether", "balde e isqueiro", 9600, "LAVA_CAST", "DIAMOND_OBSIDIAN"),
    PEARLS("Conseguir pérolas", "estar no Nether", 7200, "BARTER", "ENDERMEN"),
    HUNTER("Lidar com um caçador", "caçador por perto", 1200, "BALANCED", "CAUTIOUS", "BOLD"),
    MOB("Lidar com um monstro", "monstro atacando", 600, "BOAT", "MELEE");

    public final String description, requirement;
    public final int budgetTicks;
    public final String[] strategies;

    Goal(String description, String requirement, int budgetTicks, String... strategies) {
        this.description = description;
        this.requirement = requirement;
        this.budgetTicks = budgetTicks;
        this.strategies = strategies;
    }
}
