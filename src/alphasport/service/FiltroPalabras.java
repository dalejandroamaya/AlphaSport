package alphasport.service;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Profanity filter for comments: each blacklisted word is replaced with {@link #REEMPLAZO} before the comment is
 * stored. It recognizes upper case, accents, stretched letters ({@code idiotaaa}), plurals and simple swaps of
 * letters for digits or symbols ({@code 1d10t4}, {@code put@}). The same list and rule live in
 * {@code web/js/service/noticias.js}.
 */
public final class FiltroPalabras {

    /** Text that replaces each forbidden word. */
    public static final String REEMPLAZO = "***";

    /** Blacklist in lower case without accents; a new word must also be added to {@code noticias.js}. */
    static final List<String> PROHIBIDAS = List.of(
            "idiota", "imbecil", "estupido", "estupida", "pendejo", "pendeja", "marica", "maricon", "malparido", "malparida",
            "hijueputa", "hijodeputa", "gonorrea", "puta", "puto", "mierda", "verga", "careverga", "cabron", "cabrona",
            "huevon", "guevon", "perra", "zorra", "tarado", "tarada", "mamon", "malnacido", "pirobo", "culo", "hp", "hdp");

    // A word: letters, digits and the symbols used to disguise letters.
    private static final Pattern PALABRA = Pattern.compile("[\\p{L}\\p{N}@$]+");

    private FiltroPalabras() {
    }

    /**
     * Replaces each forbidden word with {@link #REEMPLAZO}.
     *
     * @param texto text to clean
     * @return the cleaned text, or {@code ""} for {@code null}
     */
    public static String sanear(String texto) {
        if (texto == null || texto.isEmpty()) {
            return texto == null ? "" : texto;
        }
        Matcher m = PALABRA.matcher(texto);
        StringBuilder salida = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(salida, Matcher.quoteReplacement(esProhibida(m.group()) ? REEMPLAZO : m.group()));
        }
        m.appendTail(salida);
        return salida.toString();
    }

    /**
     * Tells whether the text contains at least one forbidden word.
     *
     * @param texto text to check
     * @return {@code true} if a word would be replaced
     */
    public static boolean contieneProhibidas(String texto) {
        return !sanear(texto).equals(texto == null ? "" : texto);
    }

    // One pattern per word: each letter may repeat but not be missing (p+e+r+r+a+ matches "perraaa", never "pera");
    // plurals are accepted and long words accept any ending ("malparidos", "hijueputas").
    private static final List<Pattern> PATRONES = PROHIBIDAS.stream().map(raiz -> {
        StringBuilder r = new StringBuilder("^");
        for (char c : raiz.toCharArray()) {
            r.append(Pattern.quote(String.valueOf(c))).append('+');
        }
        r.append(raiz.length() >= 6 ? ".*" : "(e?s)?").append('$');
        return Pattern.compile(r.toString());
    }).toList();

    /**
     * Tells whether a single word is forbidden after normalizing it.
     *
     * @param palabra word to check
     * @return {@code true} if it matches a blacklisted word
     */
    static boolean esProhibida(String palabra) {
        String p = normalizar(palabra);
        return PATRONES.stream().anyMatch(patron -> patron.matcher(p).matches());
    }

    /**
     * Lower-cases a word, removes accents and reads digits and symbols as letters ({@code 1d10t4} becomes
     * {@code idiota}).
     *
     * @param palabra word to normalize
     * @return the normalized word
     */
    static String normalizar(String palabra) {
        String sinTildes = Normalizer.normalize(palabra.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        StringBuilder sb = new StringBuilder();
        for (char c : sinTildes.toCharArray()) {
            sb.append(switch (c) {
                case '0' -> 'o';
                case '1' -> 'i';
                case '3' -> 'e';
                case '4', '@' -> 'a';
                case '5', '$' -> 's';
                case '7' -> 't';
                default -> c;
            });
        }
        return sb.toString();
    }
}
