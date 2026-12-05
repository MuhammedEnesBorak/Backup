package deneme;

import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class ZipUtility {

    public static void unzip(Path zipFilePath, Path destDir) throws IOException {
        if (!Files.exists(destDir)) Files.createDirectories(destDir);

        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipFilePath))) {
            ZipEntry entry = zis.getNextEntry();

            while (entry != null) {
                Path newFile = destDir.resolve(entry.getName());

                if (entry.isDirectory()) {
                    Files.createDirectories(newFile);
                } else {
                    Files.createDirectories(newFile.getParent());
                    Files.copy(zis, newFile, StandardCopyOption.REPLACE_EXISTING);
                }

                entry = zis.getNextEntry();
            }
        }
    }

    public static void unzipWithProgress(Path zipFilePath, Path destDir, BackupManager.ProgressListener listener) throws IOException {
        if (!Files.exists(destDir)) Files.createDirectories(destDir);

        int totalEntries = 0;
        try (ZipInputStream zisCount = new ZipInputStream(Files.newInputStream(zipFilePath))) {
            while (zisCount.getNextEntry() != null) {
                totalEntries++;
            }
        }

        int processedEntries = 0;

        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipFilePath))) {
            ZipEntry entry = zis.getNextEntry();

            while (entry != null) {
                Path newFile = destDir.resolve(entry.getName());

                if (entry.isDirectory()) {
                    Files.createDirectories(newFile);
                } else {
                    Files.createDirectories(newFile.getParent());
                    Files.copy(zis, newFile, StandardCopyOption.REPLACE_EXISTING);
                }

                processedEntries++;
                int percent = (int) (((double) processedEntries / totalEntries) * 100);
                listener.onProgress(percent);

                entry = zis.getNextEntry();
            }
        }
    }

    public static List<String> listZipEntries(Path zipPath) throws IOException {
        List<String> entries = new ArrayList<>();
        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipPath))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entries.add(entry.getName());
            }
        }
        return entries;
    }
}
