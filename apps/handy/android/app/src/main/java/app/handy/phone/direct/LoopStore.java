package app.handy.phone.direct;

import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class LoopStore {
    private final Path file;
    private final Path temporary;

    public LoopStore(Path file) {
        this.file = file;
        this.temporary = file.resolveSibling(file.getFileName().toString() + ".new");
    }

    public LoopLibrary load() throws IOException {
        if (Files.notExists(file)) return new LoopLibrary();
        try (InputStream input = Files.newInputStream(file); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (bytes.size() + count > 400000) throw new IOException("Loop library is too large");
                bytes.write(
                    buffer,
                    0,
                    count
                );
            }
            return LoopLibrary.decode(bytes.toByteArray());
        }
    }

    public void save(byte[] snapshot) throws IOException {
        try (FileOutputStream output = new FileOutputStream(temporary.toFile())) {
            output.write(snapshot);
            output.getFD().sync();
        }
        Files.move(
            temporary,
            file,
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING
        );
    }
}
