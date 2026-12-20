package org.saltslostitems;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/** Publish a complete, flushed replacement and retain the previous good file. */
public final class AtomicFiles {
    private AtomicFiles() {}

    public static void write(Path file, String contents) throws IOException {
        Path directory = file.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        Path pending = Files.createTempFile(directory, file.getFileName().toString(), ".tmp");
        try {
            try (FileChannel channel = FileChannel.open(pending, StandardOpenOption.WRITE)) {
                ByteBuffer bytes = StandardCharsets.UTF_8.encode(contents);
                while (bytes.hasRemaining()) {
                    channel.write(bytes);
                }
                channel.force(true);
            }
            if (!Files.notExists(file, LinkOption.NOFOLLOW_LINKS)) {
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                    throw new IOException("Expected a regular file at " + file);
                }
                Path backup = Files.createTempFile(directory, file.getFileName().toString(), ".bak.tmp");
                try {
                    Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
                    replace(backup, file.resolveSibling(file.getFileName() + ".bak"));
                } finally {
                    Files.deleteIfExists(backup);
                }
            }
            replace(pending, file);
        } finally {
            Files.deleteIfExists(pending);
        }
    }

    private static void replace(Path pending, Path file) throws IOException {
        try {
            Files.move(pending, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException unsupported) {
            // Both files are on the same filesystem. The .bak still protects the previous version.
            Files.move(pending, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
