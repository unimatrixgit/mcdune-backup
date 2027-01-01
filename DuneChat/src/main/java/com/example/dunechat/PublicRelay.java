package com.example.dunechat;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;

/** Same-host public chat. Directory is provisioned mode 0700, owned by the game service. */
final class PublicRelay {
    record Line(UUID sender,String name,String text) {}
    private final Path dir;
    private final String origin = UUID.randomUUID().toString();
    private final Set<Path> seen = new HashSet<>();

    PublicRelay(Path dir) throws IOException {
        this.dir = dir;
        if (!Files.isDirectory(dir)) throw new IOException("Missing chat directory");
        try (var files = Files.newDirectoryStream(dir,"*.chat")) {
            for (Path file : files) seen.add(file);
        }
    }

    void publish(Line line) throws IOException {
        Path tmp = Files.createTempFile(dir,origin,".tmp");
        try {
            try (var out = new DataOutputStream(Files.newOutputStream(tmp))) {
                out.writeUTF(line.sender.toString());
                out.writeUTF(line.name);
                out.writeUTF(line.text);
            }
            Files.move(tmp, tmp.resolveSibling(tmp.getFileName()+".chat"),StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(tmp); }
    }

    void poll(Consumer<Line> deliver) throws IOException {
        Set<Path> current = new HashSet<>();
        long cutoff = System.currentTimeMillis()-10000;
        try (var files = Files.newDirectoryStream(dir,"*.chat")) {
            for (Path file : files) {
                try {
                    if (Files.getLastModifiedTime(file).toMillis()<cutoff) {
                        Files.deleteIfExists(file);
                        continue;
                    }
                    current.add(file);
                    if (file.getFileName().toString().startsWith(origin) || !seen.add(file)) continue;
                    try (var in = new DataInputStream(Files.newInputStream(file))) {
                        deliver.accept(new Line(UUID.fromString(in.readUTF()),in.readUTF(),in.readUTF()));
                    }
                } catch (NoSuchFileException ignored) { /* Another backend expired it. */ }
            }
        }
        seen.retainAll(current);
    }
}
