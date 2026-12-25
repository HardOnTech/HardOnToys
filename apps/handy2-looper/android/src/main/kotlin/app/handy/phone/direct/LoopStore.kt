package app.handy.phone.direct

import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

class LoopStore {
    private val file: Path
    private val temporary: Path

    constructor(file: Path) {
        this.file = file
        this.temporary = file.resolveSibling(file.getFileName().toString() + ".new")
    }

    fun load(): LoopLibrary {
        if (Files.notExists(file)) {
            return LoopLibrary()
        }
        Files.newInputStream(file).use { input ->
            ByteArrayOutputStream().use { bytes ->
                val buffer = ByteArray(4096)
                var count: Int
                while (true) {
                    count = input.read(buffer)
                    if (count == -1) break
                    if (bytes.size() + count > 400000) {
                        throw IOException("Loop library is too large")
                    }
                    bytes.write(buffer, 0, count)
                }
                return LoopLibrary.decode(bytes.toByteArray())
            }
        }
    }

    fun save(snapshot: ByteArray) {
        FileOutputStream(temporary.toFile()).use { output ->
            output.write(snapshot)
            output.getFD().sync()
        }
        Files.move(
            temporary,
            file,
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
    }
}
