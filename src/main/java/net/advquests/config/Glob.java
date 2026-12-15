package net.advquests.config;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Padroes usados na config para casar IDs de advancements (ex.: "botania:main/root").
 * <ul>
 *   <li>{@code *} casa qualquer sequencia; {@code ?} casa um caractere</li>
 *   <li>Sem ':' e sem curinga, o padrao e tratado como namespace: "botania" == "botania:*"</li>
 * </ul>
 * Para abas (advancement raiz) ha ainda a referencia de aba, veja {@link #tabSpecificity}.
 */
public final class Glob {
    private static final Map<String, Pattern> CACHE = new ConcurrentHashMap<>();

    private Glob() {
    }

    public static boolean matches(String pattern, String id) {
        if (pattern == null || pattern.isBlank()) return false;
        return CACHE.computeIfAbsent(pattern.trim(), Glob::compile).matcher(id).matches();
    }

    private static Pattern compile(String p) {
        if (p.indexOf(':') < 0 && p.indexOf('*') < 0 && p.indexOf('?') < 0) {
            p = p + ":*";
        }
        StringBuilder rx = new StringBuilder();
        for (char c : p.toCharArray()) {
            switch (c) {
                case '*' -> rx.append(".*");
                case '?' -> rx.append('.');
                default -> rx.append(Pattern.quote(String.valueOf(c)));
            }
        }
        return Pattern.compile(rx.toString());
    }

    /** Padrao nao casa com a aba. */
    public static final int NO_MATCH = -1;
    /** Namespace inteiro: "create" (ou curinga sem ':' como "ars_*"). */
    public static final int NAMESPACE = 0;
    /** Curinga com ':' como "minecraft:story/*". */
    public static final int WILDCARD = 1;
    /** Referencia de aba: "botania:main" casa com a raiz "botania:main/root" (e qualquer "botania:main/..."). */
    public static final int TAB = 2;
    /** ID exato do advancement raiz: "create:root". */
    public static final int EXACT = 3;

    /**
     * Diz se {@code pattern} casa com a aba cujo advancement raiz e {@code rootId} e, se casar, quao
     * especifico ele e. Quanto maior, mais especifico; usado para que uma referencia a uma aba
     * especifica venca o namespace inteiro do mod, independente da ordem dos grupos na config.
     *
     * @return {@link #NO_MATCH}, {@link #NAMESPACE}, {@link #WILDCARD}, {@link #TAB} ou {@link #EXACT}
     */
    public static int tabSpecificity(String pattern, String rootId) {
        if (pattern == null || pattern.isBlank() || rootId == null) return NO_MATCH;
        String p = pattern.trim();
        boolean wildcard = p.indexOf('*') >= 0 || p.indexOf('?') >= 0;
        boolean hasColon = p.indexOf(':') >= 0;

        if (!hasColon) return matches(p, rootId) ? NAMESPACE : NO_MATCH;
        if (wildcard) return matches(p, rootId) ? WILDCARD : NO_MATCH;

        if (p.equals(rootId)) return EXACT;
        while (p.endsWith("/")) p = p.substring(0, p.length() - 1);
        if (p.equals(rootId)) return EXACT;
        if (!p.endsWith(":") && rootId.startsWith(p + "/")) return TAB;
        return NO_MATCH;
    }

    /**
     * Forma curta de referenciar uma aba na config: "botania:main/root" -> "botania:main".
     * Raizes que nao terminam em "/root" (ex.: "create:root") sao referenciadas pelo ID completo.
     */
    public static String tabReference(String rootId) {
        if (rootId.endsWith("/root")) {
            String ref = rootId.substring(0, rootId.length() - "/root".length());
            if (!ref.endsWith(":")) return ref;
        }
        return rootId;
    }
}
