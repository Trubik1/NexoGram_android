package com.radolyn.ayugram.nexogram;

import java.util.HashMap;
import java.util.Map;

/**
 * Конвертер раскладки клавиатуры QWERTY <-> ЙЦУКЕН (например: ghbdtn -> привет).
 */
public final class NexogramLayoutConverter {

    private static final String EN = "`qwertyuiop[]asdfghjkl;'zxcvbnm,./~QWERTYUIOP{}ASDFGHJKL:\"ZXCVBNM<>?@#$^&";
    private static final String RU = "ёйцукенгшщзхъфывапролджэячсмитьбю.ЁЙЦУКЕНГШЩЗХЪФЫВАПРОЛДЖЭЯЧСМИТЬБЮ,\"№;:?";

    private static final Map<Character, Character> EN_TO_RU = new HashMap<>();
    private static final Map<Character, Character> RU_TO_EN = new HashMap<>();

    static {
        int len = Math.min(EN.length(), RU.length());
        for (int i = 0; i < len; i++) {
            char e = EN.charAt(i);
            char r = RU.charAt(i);
            EN_TO_RU.put(e, r);
            RU_TO_EN.put(r, e);
        }
    }

    private NexogramLayoutConverter() {
    }

    public static String convert(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        int latin = 0;
        int cyrillic = 0;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                latin++;
            } else if ((c >= 'а' && c <= 'я') || (c >= 'А' && c <= 'Я') || c == 'ё' || c == 'Ё') {
                cyrillic++;
            }
        }
        Map<Character, Character> map = latin >= cyrillic ? EN_TO_RU : RU_TO_EN;
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            Character mapped = map.get(c);
            sb.append(mapped != null ? mapped : c);
        }
        return sb.toString();
    }
}
