package com.simplesetupmc.chatpatrol.checks;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextNormalizer {

    private static final Map<Character, Character> SUBSTITUTIONS = Map.ofEntries(
            Map.entry('0', 'o'), Map.entry('°', 'o'), Map.entry('º', 'o'), Map.entry('¤', 'o'),
            Map.entry('1', 'i'), Map.entry('!', 'i'), Map.entry('|', 'i'), Map.entry('¡', 'i'),
            Map.entry('3', 'e'), Map.entry('€', 'e'), Map.entry('£', 'e'),
            Map.entry('4', 'a'), Map.entry('@', 'a'),
            Map.entry('5', 's'), Map.entry('$', 's'),
            Map.entry('6', 'g'), Map.entry('9', 'g'), Map.entry('&', 'g'),
            Map.entry('7', 't'), Map.entry('+', 't'),
            Map.entry('8', 'b'),
            Map.entry('а', 'a'), Map.entry('е', 'e'), Map.entry('і', 'i'), Map.entry('ї', 'i'),
            Map.entry('о', 'o'), Map.entry('с', 'c'), Map.entry('у', 'y'), Map.entry('х', 'x'),
            Map.entry('р', 'p'), Map.entry('ԛ', 'q'), Map.entry('ɡ', 'g'), Map.entry('г', 'r'),
            Map.entry('ı', 'i')
    );

    private TextNormalizer() {}

    public static List<String> variants(String text) {
        Set<String> variants = new LinkedHashSet<>();
        variants.add(text.toLowerCase());
        variants.add(normalize(text));
        return new ArrayList<>(variants);
    }

    public static String findSplitMatch(String normalized, Pattern pattern) {
        String[] tokens = normalized.split(" ");
        if (tokens.length < 2) return null;

        int[] tokenEnds = new int[tokens.length];
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < tokens.length; i++) {
            joined.append(tokens[i]);
            tokenEnds[i] = joined.length();
        }

        Matcher matcher = pattern.matcher(joined);
        int tokenStart = 0;
        for (int i = 0; i < tokens.length; i++) {
            matcher.region(tokenStart, joined.length());
            if (matcher.lookingAt() && matcher.end() > tokenEnds[i]) {
                int end = matcher.end();
                int endToken = i;
                while (tokenEnds[endToken] < end) endToken++;
                String remainder = joined.substring(end, tokenEnds[endToken]);
                if (remainder.matches("[sz]{0,2}")) {
                    return matcher.group();
                }
            }
            tokenStart = tokenEnds[i];
        }
        return null;
    }

    public static String normalize(String text) {
        String decomposed = Normalizer.normalize(text.toLowerCase(), Normalizer.Form.NFKD)
                .replaceAll("\\p{M}", "");
        StringBuilder out = new StringBuilder(decomposed.length());
        for (char c : decomposed.toCharArray()) {
            Character sub = SUBSTITUTIONS.get(c);
            if (sub != null) {
                out.append(sub);
            } else if ((c >= 'a' && c <= 'z') || Character.isWhitespace(c)) {
                out.append(c);
            }
        }
        return out.toString().trim().replaceAll("\\s+", " ");
    }
}
