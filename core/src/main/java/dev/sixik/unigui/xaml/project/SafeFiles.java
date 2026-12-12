package dev.sixik.unigui.xaml.project;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Запись файла целиком: данные попадают во временный файл рядом и лишь потом встают на место прежнего. Если игра
 * упадёт посреди записи, на диске останется прежний файл, а не его обрывок.
 */
final class SafeFiles {
    private static final String TEMPORARY = ".unigui-tmp";

    private SafeFiles() {
    }

    /**
     * @param target файл; папки над ним создаются
     * @param data   содержимое
     * @throws IOException при ошибке записи; прежний файл в этом случае цел
     */
    static void write(Path target, byte[] data) throws IOException {
        if (target.getParent() != null) Files.createDirectories(target.getParent());
        Path temporary = target.resolveSibling(target.getFileName() + TEMPORARY);
        try {
            Files.write(temporary, data);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /**
     * @param file файл
     * @return {@code true} для временного файла, оставшегося от прерванной записи
     */
    static boolean temporary(Path file) {
        return file.getFileName().toString().endsWith(TEMPORARY);
    }
}
