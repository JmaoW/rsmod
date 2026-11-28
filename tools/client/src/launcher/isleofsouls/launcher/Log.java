package isleofsouls.launcher;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Appends to {@code <home>/logs/launcher.log}; players can send this file when something breaks. */
final class Log {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static PrintWriter out;
    private static Path file;

    private Log() {}

    static synchronized void init(Path logFile) {
        file = logFile;
        try {
            Files.createDirectories(logFile.getParent());
            if (Files.exists(logFile) && Files.size(logFile) > 2_000_000) {
                Files.move(logFile, logFile.resolveSibling("launcher.old.log"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            out = new PrintWriter(Files.newBufferedWriter(logFile, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND), true);
        } catch (IOException e) {
            System.err.println("Cannot open log " + logFile + ": " + e);
        }
    }

    static Path file() {
        return file;
    }

    static synchronized void info(String msg) {
        String line = LocalDateTime.now().format(TIME) + " " + msg;
        System.out.println(line);
        if (out != null) {
            out.println(line);
        }
    }

    static synchronized void error(String msg, Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        info("ERROR " + msg + ": " + sw);
    }
}
