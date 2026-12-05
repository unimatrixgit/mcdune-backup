package com.dunerealms.lobbyaccount;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.UUID;

final class AccountJournal {
    enum Phase { PENDING, ACK, DONE, HELD }

    record Entry(UUID player, UUID request, String name, Phase phase) {
        Entry advance(Phase next) {
            return new Entry(player, request, name, next);
        }
    }

    private final Path folder;
    private final boolean posix;

    AccountJournal(Path folder) throws IOException {
        this.folder = folder.toAbsolutePath().normalize();
        posix = folder.getFileSystem().supportedFileAttributeViews().contains("posix");
        Files.createDirectories(this.folder, permissions("rwx------"));
        if (!this.folder.toRealPath().equals(this.folder)) throw new IOException("Invalid provisioning journal directory");
        if (posix && !Files.getPosixFilePermissions(this.folder).equals(PosixFilePermissions.fromString("rwx------"))) {
            throw new IOException("Provisioning journal directory must be private");
        }
    }

    Entry read(UUID player) throws IOException {
        Path path = path(player);
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return null;
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > 256)
            throw new IOException("Invalid provisioning receipt");
        try {
            var rows = Files.readAllLines(path, StandardCharsets.UTF_8);
            if (rows.size() != 4 || !player.equals(UUID.fromString(rows.get(0))) || !validName(rows.get(2)))
                throw new IllegalArgumentException();
            return new Entry(player, UUID.fromString(rows.get(1)), rows.get(2), Phase.valueOf(rows.get(3)));
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Invalid provisioning receipt");
        }
    }

    Entry admit(UUID player, String name) throws IOException {
        Entry entry = read(player);
        if (entry != null) return entry;
        entry = new Entry(player, UUID.randomUUID(), name, Phase.PENDING);
        write(entry);
        return entry;
    }

    void write(Entry entry) throws IOException {
        if (!validName(entry.name())) throw new IOException("Invalid verified player name");
        Path tmp = Files.createTempFile(folder, ".receipt-", ".tmp", permissions("rw-------"));
        try {
            String text = entry.player() + "\n" + entry.request() + "\n" + entry.name() + "\n" + entry.phase() + "\n";
            try (FileChannel output = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = StandardCharsets.UTF_8.encode(text);
                while (buffer.hasRemaining()) output.write(buffer);
                output.force(true);
            }
            Files.move(tmp, path(entry.player()), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            if (posix) {
                try (FileChannel directory = FileChannel.open(folder, StandardOpenOption.READ)) {
                    directory.force(true);
                }
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    static boolean validName(String name) {
        return name != null && name.matches("[A-Za-z0-9_.-]{1,32}");
    }

    private Path path(UUID player) {
        return folder.resolve(player + ".receipt");
    }

    private FileAttribute<?>[] permissions(String mode) {
        return posix ? new FileAttribute<?>[]{PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(mode))}
            : new FileAttribute<?>[0];
    }
}
