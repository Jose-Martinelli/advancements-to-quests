package net.advquests.generator;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Layout "compact" dos capitulos: arvore da esquerda para a direita, como no vanilla, mas os filhos
 * que nao tem filhos (folhas) sao distribuidos em uma grade de varias colunas ao lado do pai, em vez
 * de uma coluna unica enorme. Os filhos que tem descendentes ficam empilhados abaixo da grade, cada um
 * com sua propria subarvore.
 * <p>
 * As posicoes sao em "celulas" (1 = uma quest); o gerador multiplica por spacing_x / spacing_y.
 * A raiz fica em (0, 0).
 */
final class TreeLayout {
    private final int maxColumnSize;
    private final Map<Advancement, List<Advancement>> children = new HashMap<>();
    private final Map<ResourceLocation, double[]> positions = new HashMap<>();

    /** Bloco ja posicionado de uma subarvore: posicoes relativas ao canto superior esquerdo. */
    private record Block(double width, double height, Map<Advancement, double[]> pos) {
    }

    private TreeLayout(int maxColumnSize) {
        this.maxColumnSize = Math.max(1, maxColumnSize);
    }

    /**
     * Calcula as posicoes das quests de uma aba.
     *
     * @param root     advancement raiz da aba
     * @param members  advancements da aba que viram quests
     * @param included todos os advancements que viram quests (para achar o pai efetivo)
     */
    static Map<ResourceLocation, double[]> compute(Advancement root, List<Advancement> members,
                                                   Set<ResourceLocation> included, int maxColumnSize) {
        TreeLayout layout = new TreeLayout(maxColumnSize);
        for (Advancement adv : members) {
            if (adv == root) continue;
            // Mesmo pai usado na dependencia: o ancestral mais proximo que tambem virou quest.
            Advancement parent = adv.getParent();
            while (parent != null && !included.contains(parent.getId())) parent = parent.getParent();
            if (parent != null) layout.children.computeIfAbsent(parent, k -> new ArrayList<>()).add(adv);
        }
        // Mantem a ordem visual do vanilla (de cima para baixo).
        Comparator<Advancement> vanillaOrder = Comparator
                .comparingDouble((Advancement a) -> {
                    DisplayInfo d = a.getDisplay();
                    return d == null ? 0 : d.getY();
                })
                .thenComparing(a -> a.getId().toString());
        layout.children.values().forEach(list -> list.sort(vanillaOrder));

        Block block = layout.layout(root);
        double[] rootPos = block.pos().get(root);
        for (Map.Entry<Advancement, double[]> e : block.pos().entrySet()) {
            double[] p = e.getValue();
            layout.positions.put(e.getKey().getId(), new double[]{p[0] - rootPos[0], p[1] - rootPos[1]});
        }
        return layout.positions;
    }

    private Block layout(Advancement node) {
        List<Advancement> kids = children.getOrDefault(node, List.of());
        List<Advancement> leaves = new ArrayList<>();
        List<Advancement> branches = new ArrayList<>();
        for (Advancement k : kids) {
            if (children.containsKey(k)) branches.add(k);
            else leaves.add(k);
        }

        Map<Advancement, double[]> pos = new HashMap<>();
        double y = 0;
        double width = 1;

        // 1) Folhas em grade: no maximo max_column_size por coluna, linhas equilibradas.
        if (!leaves.isEmpty()) {
            int cols = (leaves.size() + maxColumnSize - 1) / maxColumnSize;
            int rows = (leaves.size() + cols - 1) / cols;
            for (int i = 0; i < leaves.size(); i++) {
                // Preenche coluna por coluna, para a ordem do vanilla continuar de cima para baixo.
                int col = i / rows;
                int row = i % rows;
                pos.put(leaves.get(i), new double[]{1 + col, y + row});
            }
            y += rows;
            width = Math.max(width, 1 + cols);
        }

        // 2) Filhos com descendentes: cada subarvore empilhada abaixo.
        for (Advancement b : branches) {
            Block sub = layout(b);
            for (Map.Entry<Advancement, double[]> e : sub.pos().entrySet()) {
                double[] p = e.getValue();
                pos.put(e.getKey(), new double[]{1 + p[0], y + p[1]});
            }
            y += sub.height();
            width = Math.max(width, 1 + sub.width());
        }

        double height = Math.max(1, y);
        // O no fica centralizado verticalmente em relacao aos filhos.
        pos.put(node, new double[]{0, y == 0 ? 0 : (y - 1) / 2.0});
        return new Block(width, height, pos);
    }
}
