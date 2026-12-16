import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.AbstractAction;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.undo.UndoManager;

public class NotepadWindow extends JFrame {
    private final JTextArea textArea = new JTextArea();
    private final JLabel status = new JLabel();
    private final UndoManager undoManager = new UndoManager();
    private Path currentFile;
    private boolean saved = true;
    private boolean updatingText;
    private int searchFrom;
    private boolean darkMode;

    public NotepadWindow() {
        super("Notatnik — nowy plik");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(800, 600);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        textArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        textArea.getDocument().addUndoableEditListener(e -> undoManager.addEdit(e.getEdit()));
        add(new JScrollPane(textArea), BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        setJMenuBar(createMenuBar());

        textArea.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { documentChanged(); }
            public void removeUpdate(DocumentEvent e) { documentChanged(); }
            public void changedUpdate(DocumentEvent e) { documentChanged(); }
        });
        addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowClosing(java.awt.event.WindowEvent e) { exitApp(); }
        });
        updateStatus();
    }

    private JMenuBar createMenuBar() {
        JMenuBar bar = new JMenuBar();
        JMenu file = new JMenu("Plik");
        addItem(file, "Nowy", KeyEvent.VK_N, this::newFile);
        addItem(file, "Otwórz", KeyEvent.VK_O, this::openFile);
        addItem(file, "Zapisz", KeyEvent.VK_S, this::saveFile);
        addItem(file, "Zapisz jako", -1, this::saveAs);
        file.addSeparator();
        addItem(file, "Wyjdź", -1, this::exitApp);
        bar.add(file);

        JMenu edit = new JMenu("Edycja");
        addItem(edit, "Cofnij", KeyEvent.VK_Z, () -> { if (undoManager.canUndo()) undoManager.undo(); });
        addItem(edit, "Ponów", KeyEvent.VK_Y, () -> { if (undoManager.canRedo()) undoManager.redo(); });
        edit.addSeparator();
        addItem(edit, "Wytnij", KeyEvent.VK_X, textArea::cut);
        addItem(edit, "Kopiuj", KeyEvent.VK_C, textArea::copy);
        addItem(edit, "Wklej", KeyEvent.VK_V, textArea::paste);
        addItem(edit, "Znajdź", KeyEvent.VK_F, this::findText);
        JCheckBoxMenuItem wrap = new JCheckBoxMenuItem("Zawijanie wierszy", true);
        wrap.addActionListener(e -> textArea.setLineWrap(wrap.isSelected()));
        edit.add(wrap);
        JMenu fontMenu = new JMenu("Rozmiar czcionki");
        for (int size : new int[]{12, 14, 16, 20}) {
            addItem(fontMenu, String.valueOf(size), -1, () -> textArea.setFont(textArea.getFont().deriveFont((float) size)));
        }
        edit.add(fontMenu);
        JCheckBoxMenuItem theme = new JCheckBoxMenuItem("Ciemny motyw");
        theme.addActionListener(e -> { darkMode = theme.isSelected(); applyTheme(); });
        edit.add(theme);
        bar.add(edit);
        return bar;
    }

    private void addItem(JMenu menu, String title, int key, Runnable action) {
        JMenuItem item = new JMenuItem(title);
        if (key >= 0) item.setAccelerator(KeyStroke.getKeyStroke(key, InputEvent.CTRL_DOWN_MASK));
        item.addActionListener(e -> action.run());
        menu.add(item);
    }

    private void documentChanged() {
        if (!updatingText) saved = false;
        updateStatus();
    }

    private void updateStatus() {
        String text = textArea.getText().trim();
        int words = text.isEmpty() ? 0 : text.split("\\s+").length;
        status.setText("  Znaki: " + textArea.getText().length() + " | Słowa: " + words + " | " + (saved ? "Zapisano" : "Niezapisane zmiany"));
        setTitle((currentFile == null ? "nowy plik" : currentFile.getFileName()) + (saved ? "" : " *") + " — Notatnik");
    }

    private boolean confirmSave() {
        if (saved) return true;
        int answer = JOptionPane.showConfirmDialog(this, "Zapisać zmiany?", "Niezapisane zmiany", JOptionPane.YES_NO_CANCEL_OPTION);
        if (answer == JOptionPane.CANCEL_OPTION || answer == JOptionPane.CLOSED_OPTION) return false;
        return answer != JOptionPane.YES_OPTION || saveFile();
    }

    private void newFile() {
        if (!confirmSave()) return;
        updatingText = true;
        textArea.setText("");
        undoManager.discardAllEdits();
        updatingText = false;
        currentFile = null;
        saved = true;
        searchFrom = 0;
        updateStatus();
    }

    private void openFile() {
        if (!confirmSave()) return;
        JFileChooser chooser = new JFileChooser();
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            currentFile = chooser.getSelectedFile().toPath();
            updatingText = true;
            textArea.setText(Files.readString(currentFile, StandardCharsets.UTF_8));
            undoManager.discardAllEdits();
            updatingText = false;
            saved = true;
            updateStatus();
        } catch (IOException ex) {
            updatingText = false;
            showError("Nie udało się otworzyć pliku", ex);
        }
    }

    private boolean saveFile() {
        if (currentFile == null) return saveAs();
        try {
            Files.writeString(currentFile, textArea.getText(), StandardCharsets.UTF_8);
            saved = true;
            updateStatus();
            return true;
        } catch (IOException ex) {
            showError("Nie udało się zapisać pliku", ex);
            return false;
        }
    }

    private boolean saveAs() {
        JFileChooser chooser = new JFileChooser();
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return false;
        Path selected = chooser.getSelectedFile().toPath();
        if (!selected.getFileName().toString().toLowerCase().endsWith(".txt")) selected = Path.of(selected + ".txt");
        currentFile = selected;
        return saveFile();
    }

    private void exitApp() {
        if (confirmSave()) dispose();
    }

    private void findText() {
        String query = JOptionPane.showInputDialog(this, "Szukaj:");
        if (query == null || query.isEmpty()) return;
        String content = textArea.getText();
        // Szukaj od końca poprzedniego zaznaczenia i wróć na początek po dojściu do końca.
        int found = content.indexOf(query, Math.min(searchFrom, content.length()));
        if (found < 0 && searchFrom > 0) found = content.indexOf(query);
        if (found < 0) {
            JOptionPane.showMessageDialog(this, "Nie znaleziono tekstu.");
            return;
        }
        textArea.requestFocusInWindow();
        textArea.select(found, found + query.length());
        searchFrom = found + query.length();
    }

    private void applyTheme() {
        Color background = darkMode ? new Color(40, 42, 46) : Color.WHITE;
        Color foreground = darkMode ? new Color(230, 230, 230) : Color.BLACK;
        textArea.setBackground(background);
        textArea.setForeground(foreground);
        textArea.setCaretColor(foreground);
        status.setOpaque(true);
        status.setBackground(darkMode ? new Color(55, 57, 61) : new Color(240, 240, 240));
        status.setForeground(foreground);
    }

    private void showError(String message, IOException ex) {
        JOptionPane.showMessageDialog(this, message + ":\n" + ex.getMessage(), "Błąd", JOptionPane.ERROR_MESSAGE);
    }
}
