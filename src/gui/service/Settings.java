package gui.service;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Properties;

/** Server address remembered between launches (~/.dictionnaire/settings.properties). */
public final class Settings {

    public static final String DEFAULT_HOST = "localhost";
    public static final int DEFAULT_PORT = 5000;

    private final File file;
    private final Properties props = new Properties();

    public Settings(File dir) {
        this.file = new File(dir, "settings.properties");
        if (file.isFile()) {
            try (InputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (IOException e) {
                System.err.println("[settings] could not read " + file + ": " + e.getMessage());
            }
        }
    }

    /** Folder of the user data: ~/.dictionnaire (or -Ddictionnaire.home=...). */
    public static File dataDir() {
        String custom = System.getProperty("dictionnaire.home");
        return custom != null ? new File(custom) : new File(System.getProperty("user.home"), ".dictionnaire");
    }

    public String host() {
        return props.getProperty("host", DEFAULT_HOST);
    }

    public int port() {
        try {
            return Integer.parseInt(props.getProperty("port", String.valueOf(DEFAULT_PORT)));
        } catch (NumberFormatException e) {
            return DEFAULT_PORT;
        }
    }

    public void setServer(String host, int port) {
        props.setProperty("host", host);
        props.setProperty("port", String.valueOf(port));
        File dir = file.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) return;
        try (OutputStream out = new FileOutputStream(file)) {
            props.store(out, "Dictionnaire - desktop client");
        } catch (IOException e) {
            System.err.println("[settings] could not write " + file + ": " + e.getMessage());
        }
    }
}
