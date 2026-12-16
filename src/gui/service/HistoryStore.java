package gui.service;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * Search history, newest first, saved in ~/.dictionnaire/history.tsv so it survives restarts.
 * Only real answers of the server are recorded (found / not found), never network failures.
 * Used from the Event Dispatch Thread only.
 */
public final class HistoryStore {

    public static final class Entry {
        public final String word;
        public final boolean found;
        /** Beginning of the definition (found) or empty. */
        public final String snippet;
        public final long time;

        Entry(String word, boolean found, String snippet, long time) {
            this.word = word;
            this.found = found;
            this.snippet = snippet == null ? "" : snippet;
            this.time = time;
        }
    }

    private static final int MAX = 200;

    private final File file;
    private final List<Entry> entries = new ArrayList<>();
    private final List<Runnable> listeners = new ArrayList<>();

    public HistoryStore(File dir) {
        this.file = new File(dir, "history.tsv");
        load();
    }

    public List<Entry> entries() { return Collections.unmodifiableList(entries); }

    public void addListener(Runnable r) { listeners.add(r); }

    /** Records a search; a word searched again moves back to the top. */
    public void add(String word, boolean found, String definition) {
        String key = word.trim().toLowerCase(Locale.ROOT);
        for (Iterator<Entry> it = entries.iterator(); it.hasNext(); ) {
            if (it.next().word.toLowerCase(Locale.ROOT).equals(key)) it.remove();
        }
        String snippet = definition == null ? "" : definition.replaceAll("\\s+", " ").trim();
        if (snippet.length() > 160) snippet = snippet.substring(0, 160);
        entries.add(0, new Entry(word.trim(), found, snippet, System.currentTimeMillis()));
        while (entries.size() > MAX) entries.remove(entries.size() - 1);
        save();
        fire();
    }

    public void clear() {
        entries.clear();
        save();
        fire();
    }

    private void fire() {
        for (Runnable r : listeners) r.run();
    }

    // ------------------------------------------------------------------ file

    private void load() {
        if (!file.isFile()) return;
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null && entries.size() < MAX) {
                String[] p = line.split("\t", -1);
                if (p.length < 4) continue;
                try {
                    entries.add(new Entry(p[2], "1".equals(p[1]), p[3], Long.parseLong(p[0])));
                } catch (NumberFormatException ignored) {
                    // damaged line: skip it
                }
            }
        } catch (IOException e) {
            System.err.println("[history] could not read " + file + ": " + e.getMessage());
        }
    }

    private void save() {
        File dir = file.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) return;
        try (BufferedWriter out = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8))) {
            for (Entry e : entries) {
                out.write(e.time + "\t" + (e.found ? "1" : "0") + "\t" + clean(e.word) + "\t" + clean(e.snippet));
                out.newLine();
            }
        } catch (IOException e) {
            System.err.println("[history] could not write " + file + ": " + e.getMessage());
        }
    }

    private static String clean(String s) {
        return s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }
}
