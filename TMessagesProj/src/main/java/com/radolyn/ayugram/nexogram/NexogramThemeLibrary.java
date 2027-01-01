package com.radolyn.ayugram.nexogram;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A device-local shelf of named snapshots. The name is never part of a shared link or QR. */
final class NexogramThemeLibrary {
    static final int MAX_ENTRIES = 24;
    static final int MAX_NAME = 32;
    private static final int MAX_STORAGE = MAX_ENTRIES * 512;

    enum Result { OK, INVALID, EXISTS, FULL }

    static final class Entry {
        final String name;
        final NexogramThemeShare theme;

        private Entry(String name, NexogramThemeShare theme) {
            this.name = name;
            this.theme = theme;
        }

        boolean matches(NexogramDesign design, NexogramDesign.Shape shape) {
            return theme.design.equals(design) && theme.shape == shape;
        }
    }

    private final ArrayList<Entry> entries = new ArrayList<>();

    private NexogramThemeLibrary() {}

    List<Entry> entries() { return Collections.unmodifiableList(entries); }

    boolean isFull() { return entries.size() >= MAX_ENTRIES; }

    /** Normalize whitespace and case-insensitive collisions, including composed Cyrillic letters.
     * Reject line separators, isolated surrogates and direction controls. Keep emoji joiners. */
    private static String normalize(String input) {
        if (input == null || input.length() > MAX_NAME * 4) return null;
        String raw = Normalizer.normalize(input, Normalizer.Form.NFC);
        StringBuilder name = new StringBuilder();
        boolean space = false, visible = false;
        for (int i = 0; i < raw.length(); ) {
            int cp = raw.codePointAt(i);
            i += Character.charCount(cp);
            int type = Character.getType(cp);
            if (type == Character.SPACE_SEPARATOR) {
                space = name.length() > 0;
                continue;
            }
            if (type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR
                    || type == Character.SURROGATE || type == Character.CONTROL
                    || (type == Character.FORMAT && cp != 0x200d)) return null;
            if (space) name.append(' ');
            space = false;
            name.appendCodePoint(cp);
            if (type != Character.FORMAT && type != Character.NON_SPACING_MARK
                    && type != Character.ENCLOSING_MARK && type != Character.COMBINING_SPACING_MARK) visible = true;
        }
        return visible && name.codePointCount(0, name.length()) <= MAX_NAME ? name.toString() : null;
    }

    private boolean taken(String name, Entry except) {
        for (Entry entry : entries) {
            if (entry != except && entry.name.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    Result add(String title, NexogramThemeShare theme) {
        String name = normalize(title);
        if (name == null || theme == null) return Result.INVALID;
        if (taken(name, null)) return Result.EXISTS;
        if (isFull()) return Result.FULL;
        entries.add(0, new Entry(name, theme));
        return Result.OK;
    }

    Result rename(Entry entry, String title) {
        int position = entries.indexOf(entry);
        String name = normalize(title);
        if (position < 0 || name == null) return Result.INVALID;
        if (taken(name, entry)) return Result.EXISTS;
        entries.set(position, new Entry(name, entry.theme));
        return Result.OK;
    }

    boolean update(Entry entry, NexogramThemeShare theme) {
        if (theme == null || !entries.remove(entry)) return false;
        entries.add(0, new Entry(entry.name, theme));
        return true;
    }

    boolean delete(Entry entry) {
        return entries.remove(entry);
    }

    String serialize() {
        StringBuilder output = new StringBuilder();
        for (Entry entry : entries) {
            if (output.length() != 0) output.append('\n');
            output.append(entry.name).append('\t').append(entry.theme.link());
        }
        return output.toString();
    }

    static NexogramThemeLibrary read(String data) {
        NexogramThemeLibrary library = new NexogramThemeLibrary();
        if (data == null || data.length() > MAX_STORAGE) return library;
        for (String line : data.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab <= 0 || tab != line.lastIndexOf('\t')) continue;
            String name = normalize(line.substring(0, tab));
            if (name == null || library.taken(name, null)) continue;
            NexogramThemeShare theme = NexogramThemeShare.decode(line.substring(tab + 1));
            if (theme != null) library.entries.add(new Entry(name, theme));
            if (library.isFull()) break;
        }
        return library;
    }
}
