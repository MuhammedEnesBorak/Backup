package deneme;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class BackupManager {

    private final File backupDir;
    private final File dataFolder;

    public BackupManager(File backupDir, File dataFolder) {
        this.backupDir = backupDir;
        this.dataFolder = dataFolder;
    }

    public File getBackupDir() {
        return backupDir;
    }

    @FunctionalInterface
    public interface ProgressListener {
        void onProgress(int percent);
    }

    public void createBackupZipWithProgress(List<File> sources, String prefix, ProgressListener listener) throws IOException {
        String timestamp = new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new Date());
        String zipFileName = timestamp + "_" + prefix + ".zip";
        if (!backupDir.exists()) backupDir.mkdirs();
        File zipFile = new File(backupDir, zipFileName);

        List<File> allFiles = new ArrayList<>();
        for (File source : sources) collectFilesRecursively(source, allFiles);

        int totalFiles = allFiles.size();
        int[] processedFiles = {0};

        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipFile.toPath()))) {
            for (File source : sources) {
                if (source.isFile()) {
                    addFileToZipWithProgress(source, source.getName(), zos, processedFiles, totalFiles, listener);
                } else if (source.isDirectory()) {
                    addFolderToZipWithProgress(source, source.getName(), zos, processedFiles, totalFiles, listener);
                }
            }
        }
    }

    public void createBackupZipUsingExistingName(List<File> sources, String oldZipName) throws IOException {
        String baseName = oldZipName.replaceFirst("^\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}_", "");
        String timestamp = new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new Date());
        String zipFileName = timestamp + "_" + baseName;
        File zipFile = new File(backupDir, zipFileName);
        File oldZipFile = new File(backupDir, oldZipName);

        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipFile.toPath()))) {
            List<String> newFileNames = new ArrayList<>();
            for (File source : sources) newFileNames.add(source.getName());

            if (oldZipFile.exists()) {
                addExistingZipContentsExcluding(oldZipFile, zos, newFileNames);
            }

            for (File source : sources) {
                if (source.isFile()) {
                    addFileToZip(source, source.getName(), zos);
                } else if (source.isDirectory()) {
                    addFolderToZip(source, source.getName(), zos);
                }
            }
        }
    }

    private void addExistingZipContentsExcluding(File oldZipFile, ZipOutputStream zos, List<String> excludeNames) throws IOException {
        File tempDir = new File(System.getProperty("java.io.tmpdir"), "backup_temp_" + System.currentTimeMillis());
        tempDir.mkdirs();

        try {
            ZipUtility.unzip(oldZipFile.toPath(), tempDir.toPath());
            File[] tempFiles = tempDir.listFiles();
            if (tempFiles != null) {
                for (File tempFile : tempFiles) {
                    if (!excludeNames.contains(tempFile.getName())) {
                        if (tempFile.isFile()) {
                            addFileToZip(tempFile, tempFile.getName(), zos);
                        } else if (tempFile.isDirectory()) {
                            addFolderToZip(tempFile, tempFile.getName(), zos);
                        }
                    }
                }
            }
        } finally {
            deleteRecursively(tempDir);
        }
    }

    public void clearZipMatchingEntries(File zipFile) throws IOException {
        List<String> zipEntries = ZipUtility.listZipEntries(zipFile.toPath());

        for (String entryName : zipEntries) {
            String topLevel = entryName.split("/")[0];
            File target = new File(dataFolder, topLevel);
            if (target.exists()) deleteRecursively(target);
        }
    }

    public void restoreBackupWithProgress(File zipFile, ProgressListener listener) throws IOException {
        ZipUtility.unzipWithProgress(zipFile.toPath(), dataFolder.toPath(), listener);
    }

    private void deleteRecursively(File file) throws IOException {
        if (file.isDirectory()) {
            File[] contents = file.listFiles();
            if (contents != null) for (File f : contents) deleteRecursively(f);
        }
        Files.deleteIfExists(file.toPath());
    }

    public File[] listBackups() {
        return backupDir.listFiles((dir, name) -> name.endsWith(".zip"));
    }

    private void collectFilesRecursively(File file, List<File> allFiles) {
        if (file.isFile()) allFiles.add(file);
        else if (file.isDirectory()) {
            File[] files = file.listFiles();
            if (files != null) for (File f : files) collectFilesRecursively(f, allFiles);
        }
    }

    private void addFileToZipWithProgress(File file, String entryName, ZipOutputStream zos,
                                          int[] processedFiles, int totalFiles, ProgressListener listener) throws IOException {
        zos.putNextEntry(new ZipEntry(entryName));
        Files.copy(file.toPath(), zos);
        zos.closeEntry();

        processedFiles[0]++;
        int percent = (int) (((double) processedFiles[0] / totalFiles) * 100);
        listener.onProgress(percent);
    }

    private void addFolderToZipWithProgress(File folder, String parentEntryName, ZipOutputStream zos,
                                            int[] processedFiles, int totalFiles, ProgressListener listener) throws IOException {
        File[] files = folder.listFiles();
        if (files == null || files.length == 0) {
            zos.putNextEntry(new ZipEntry(parentEntryName + "/"));
            zos.closeEntry();
            return;
        }

        for (File file : files) {
            String entryName = parentEntryName + "/" + file.getName();
            if (file.isDirectory()) {
                addFolderToZipWithProgress(file, entryName, zos, processedFiles, totalFiles, listener);
            } else {
                addFileToZipWithProgress(file, entryName, zos, processedFiles, totalFiles, listener);
            }
        }
    }

    private void addFileToZip(File file, String entryName, ZipOutputStream zos) throws IOException {
        zos.putNextEntry(new ZipEntry(entryName));
        Files.copy(file.toPath(), zos);
        zos.closeEntry();
    }

    private void addFolderToZip(File folder, String parentEntryName, ZipOutputStream zos) throws IOException {
        File[] files = folder.listFiles();
        if (files == null || files.length == 0) {
            zos.putNextEntry(new ZipEntry(parentEntryName + "/"));
            zos.closeEntry();
            return;
        }

        for (File file : files) {
            String entryName = parentEntryName + "/" + file.getName();
            if (file.isDirectory()) {
                addFolderToZip(file, entryName, zos);
            } else {
                addFileToZip(file, entryName, zos);
            }
        }
    }
}
