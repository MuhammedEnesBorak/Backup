package deneme;

import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;

public class BackupApp extends JFrame {

    // FULL path burada veriliyor
    private final String fullPath = "C:\\Users\\MUHAMMED\\Desktop\\deneme\\deneme";

    // Sadece sondaki klasör adı
    private final String lastFolderName;

    // dataFolder tam fullPath üzerinden oluşturulacak
    private final File dataFolder;

    private final BackupManager backupManager;

    private final JPanel folderCheckboxPanel = new JPanel();
    private final List<JCheckBox> checkBoxes = new ArrayList<>();

    private final DefaultListModel<String> backupListModel = new DefaultListModel<>();
    private final JList<String> backupList = new JList<>(backupListModel);
    private final File selectionFile = new File("selected_files.txt");

    private final JProgressBar progressBar = new JProgressBar(0, 100);
    private final JButton backupBtn = new JButton("Backup Al");
    private final JButton restoreBtn = new JButton("Backup Yükle");

    // İzin verilen dosya/klasör isimleri
    private final Set<String> allowedNames = Set.of("Test_1", "Test_2", "Test_3","Test_4");

    public BackupApp() {
        // fullPath'ten sondaki klasör adını al
        File fullPathFile = new File(System.getProperty("user.dir"));
        lastFolderName = fullPathFile.getName();

        // dataFolder'ı fullPath ile oluştur
        dataFolder = new File(fullPath);

        setTitle("Backup Uygulaması ");
        setSize(800, 400);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        File backupDir = new File("backup");
        backupManager = new BackupManager(backupDir, dataFolder);

        folderCheckboxPanel.setLayout(new BoxLayout(folderCheckboxPanel, BoxLayout.Y_AXIS));
        JScrollPane scrollLeft = new JScrollPane(folderCheckboxPanel);
        scrollLeft.setBorder(BorderFactory.createTitledBorder(lastFolderName));

        setButtonSize(backupBtn);
        setButtonSize(restoreBtn);
        restoreBtn.setFont(new Font("Arial", Font.PLAIN, 12));

        JPanel leftPanel = new JPanel(new BorderLayout());
        leftPanel.add(scrollLeft, BorderLayout.CENTER);
        JPanel backupBtnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
        backupBtnPanel.add(backupBtn);
        leftPanel.add(backupBtnPanel, BorderLayout.SOUTH);

        JScrollPane scrollRight = new JScrollPane(backupList);
        scrollRight.setBorder(BorderFactory.createTitledBorder("Backup Dosyaları"));

        JPanel rightPanel = new JPanel(new BorderLayout());
        rightPanel.add(scrollRight, BorderLayout.CENTER);
        JPanel restoreBtnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
        restoreBtnPanel.add(restoreBtn);
        rightPanel.add(restoreBtnPanel, BorderLayout.SOUTH);

        progressBar.setStringPainted(true);
        progressBar.setValue(0);
        progressBar.setForeground(Color.GREEN);

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, rightPanel);
        splitPane.setDividerLocation(400);

        JPanel mainPanel = new JPanel(new BorderLayout());
        mainPanel.add(splitPane, BorderLayout.CENTER);
        mainPanel.add(progressBar, BorderLayout.SOUTH);

        add(mainPanel);

        refreshFolderContents();
        refreshBackupList();
        restorePreviousSelections();

        // BACKUP AL butonu
        backupBtn.addActionListener(e -> {
            List<File> selectedFiles = getSelectedFiles();
            if (selectedFiles.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Yedeklenecek dosya veya klasör seçiniz!", "Uyarı", JOptionPane.WARNING_MESSAGE);
                return;
            }

            String name = JOptionPane.showInputDialog(this, "Yedek için bir isim girin:");
            if (name == null || name.trim().isEmpty()) {
                JOptionPane.showMessageDialog(this, "İsim boş olamaz!", "Uyarı", JOptionPane.WARNING_MESSAGE);
                return;
            }

            progressBar.setValue(0);
            progressBar.setString("Backup alınıyor...");
            backupBtn.setEnabled(false);
            restoreBtn.setEnabled(false);

            SwingWorker<Void, Integer> worker = new SwingWorker<Void, Integer>() {
                @Override
                protected Void doInBackground() throws Exception {
                    backupManager.createBackupZipWithProgress(selectedFiles, name.trim(), percent -> publish(percent));
                    return null;
                }

                @Override
                protected void process(List<Integer> chunks) {
                    progressBar.setValue(chunks.get(chunks.size() - 1));
                }

                @Override
                protected void done() {
                    progressBar.setValue(100);
                    progressBar.setString("Backup tamamlandı");
                    backupBtn.setEnabled(true);
                    restoreBtn.setEnabled(true);
                    try {
                        get();
                        saveSelections();
                        JOptionPane.showMessageDialog(BackupApp.this, "Backup başarıyla alındı.");
                        refreshBackupList();
                        restartApplication();
                    } catch (Exception ex) {
                        ex.printStackTrace();
                        JOptionPane.showMessageDialog(BackupApp.this, "Backup alınırken hata oluştu!", "Hata", JOptionPane.ERROR_MESSAGE);
                    }
                }
            };
            worker.execute();
        });

        // BACKUP YÜKLE butonu
        restoreBtn.addActionListener(e -> {
            String selected = backupList.getSelectedValue();
            if (selected == null) {
                JOptionPane.showMessageDialog(this, "Yüklemek için bir backup dosyası seçiniz.", "Uyarı", JOptionPane.WARNING_MESSAGE);
                return;
            }

            String[] options = {"Backup Al", "Devam Et", "İptal"};
            int choice = JOptionPane.showOptionDialog(
                    this,
                    "Verileri kaybetmemek için backup almak ister misiniz?",
                    "Yedekleme Önerisi",
                    JOptionPane.DEFAULT_OPTION,
                    JOptionPane.QUESTION_MESSAGE,
                    null,
                    options,
                    options[0]
            );

            if (choice == 2 || choice == JOptionPane.CLOSED_OPTION) return;

            progressBar.setValue(0);
            backupBtn.setEnabled(false);
            restoreBtn.setEnabled(false);

            SwingWorker<Void, Integer> restoreWorker = new SwingWorker<Void, Integer>() {
                @Override
                protected Void doInBackground() throws Exception {
                    File zipFile = new File(backupManager.getBackupDir(), selected);

                    // Kullanıcı "Backup Al" dediyse -> sol panelde görünen tüm öğeler yedeklenecek
                    if (choice == 0) {
                        List<File> allFileList = new ArrayList<>();
                        for (JCheckBox box : checkBoxes) {
                            File f = new File(dataFolder, box.getText());
                            if (f.exists()) {
                                allFileList.add(f);
                            }
                        }

                        if (!allFileList.isEmpty()) {
                            progressBar.setString("Yedekleme yapılıyor...");
                            backupManager.createBackupZipWithProgress(allFileList, selected, percent -> publish(percent));

                            // Backup bittikten sonra progress bar 100'e ulaşınca kısa beklet
                            publish(100);
                            Thread.sleep(300);
                            saveSelections();
                            refreshBackupList();
                        }
                    }

                    // Restore işlemi
                    progressBar.setValue(0);
                    progressBar.setString("Backup geri yükleniyor...");
                    backupManager.clearZipMatchingEntries(zipFile);
                    backupManager.restoreBackupWithProgress(zipFile, percent -> publish(percent));

                    return null;
                }

                @Override
                protected void process(List<Integer> chunks) {
                    progressBar.setValue(chunks.get(chunks.size() - 1));
                }

                @Override
                protected void done() {
                    progressBar.setValue(100);
                    progressBar.setString("İşlem tamamlandı");
                    backupBtn.setEnabled(true);
                    restoreBtn.setEnabled(true);
                    try {
                        get();
                        JOptionPane.showMessageDialog(BackupApp.this, "Yedek başarıyla geri yüklendi.");
                        refreshFolderContents();
                        restartApplication();
                    } catch (Exception ex) {
                        ex.printStackTrace();
                        JOptionPane.showMessageDialog(BackupApp.this, "Yükleme sırasında hata oluştu!", "Hata", JOptionPane.ERROR_MESSAGE);
                    }
                }
            };

            restoreWorker.execute();
        });
    }

    private void refreshFolderContents() {
        folderCheckboxPanel.removeAll();
        checkBoxes.clear();

        if (!dataFolder.exists() || !dataFolder.isDirectory()) {
            JOptionPane.showMessageDialog(this,
                    "Klasör bulunamadı veya klasör değil:\n" + dataFolder.getAbsolutePath(),
                    "Hata",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }

        File[] files = dataFolder.listFiles();
        if (files != null) {
            for (File f : files) {
                // İzin verilen isimler ile filtrele
                if (allowedNames.contains(f.getName())) {
                    JCheckBox box = new JCheckBox(f.getName());
                    checkBoxes.add(box);
                    folderCheckboxPanel.add(box);
                }
            }
        }
        folderCheckboxPanel.revalidate();
        folderCheckboxPanel.repaint();
    }

    private void refreshBackupList() {
        backupListModel.clear();
        File[] backups = backupManager.listBackups();
        if (backups != null) {
            Arrays.sort(backups, Comparator.comparingLong(File::lastModified).reversed());
            for (File b : backups) {
                backupListModel.addElement(b.getName());
            }
        }
    }

    private List<File> getSelectedFiles() {
        List<File> selected = new ArrayList<>();
        for (JCheckBox box : checkBoxes) {
            if (box.isSelected()) {
                File f = new File(dataFolder, box.getText());
                if (f.exists()) selected.add(f);
            }
        }
        return selected;
    }

    private void setButtonSize(JButton button) {
        Dimension size = new Dimension(150, 30);
        button.setPreferredSize(size);
        button.setMinimumSize(size);
        button.setMaximumSize(size);
        button.setFont(new Font("Arial", Font.PLAIN, 12));
    }

    private void restartApplication() {
        SwingUtilities.invokeLater(() -> {
            dispose();
            new BackupApp().setVisible(true);
        });
    }

    private void restorePreviousSelections() {
        if (!selectionFile.exists()) return;
        try (BufferedReader reader = new BufferedReader(new FileReader(selectionFile))) {
            String line;
            while ((line = reader.readLine()) != null) {
                for (JCheckBox box : checkBoxes) {
                    if (box.getText().equals(line)) {
                        box.setSelected(true);
                        break;
                    }
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void saveSelections() {
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(selectionFile))) {
            for (JCheckBox box : checkBoxes) {
                if (box.isSelected()) {
                    writer.write(box.getText());
                    writer.newLine();
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new BackupApp().setVisible(true));
    }
}
