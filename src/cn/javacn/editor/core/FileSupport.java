package cn.javacn.editor.core;

import cn.javacn.editor.i18n.I18n;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 文本文件的编码识别、读取与保存。
 */
public final class FileSupport {

    public static final long MAX_FILE_SIZE = 6L * 1024 * 1024;

    public record ReadResult(String text, Charset charset, String lineSeparator, boolean bom) {
    }

    private static final Set<String> TEXT_EXTENSIONS = new HashSet<>(Arrays.asList(
            "java", "txt", "md", "markdown", "properties", "xml", "json", "yml", "yaml", "gradle", "kt", "kts",
            "html", "htm", "css", "js", "ts", "sql", "csv", "ini", "conf", "bat", "cmd", "ps1", "sh",
            "c", "h", "cpp", "hpp", "cc", "py", "fxml", "gitignore", "editorconfig", "log"));

    private static final Set<String> EXCLUDED_DIRECTORIES = new HashSet<>(Arrays.asList(
            ".git", ".idea", ".vscode", ".gradle", ".javacn-build", "node_modules", "target", "build",
            "out", "bin", "dist", "__pycache__", ".mvn", ".settings"));

    private FileSupport() {
    }

    public static boolean isJavaFile(Path path) {
        return path != null && path.getFileName() != null
                && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".java");
    }

    public static boolean isSupportedTextFile(Path path) {
        if (path == null || path.getFileName() == null) {
            return false;
        }
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.equals(".gitignore") || name.equals(".editorconfig")) {
            return true;
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return false;
        }
        return TEXT_EXTENSIONS.contains(name.substring(dot + 1));
    }

    public static boolean isExcludedDirectory(Path directory) {
        if (directory == null || directory.getFileName() == null) {
            return false;
        }
        String name = directory.getFileName().toString();
        return EXCLUDED_DIRECTORIES.contains(name) || name.equals(".git");
    }

    public static boolean isVisibleInTree(Path path, boolean showAllFiles) {
        if (path == null) {
            return false;
        }
        if (Files.isDirectory(path)) {
            return !isExcludedDirectory(path);
        }
        if (showAllFiles) {
            return !isExcludedDirectory(path);
        }
        return isSupportedTextFile(path);
    }

    public static String fileName(Path path) {
        return path == null || path.getFileName() == null ? I18n.t("editor.tab.untitledBase") : path.getFileName().toString();
    }

    public static String baseName(Path path) {
        return baseName(fileName(path));
    }

    public static String baseName(String name) {
        if (name == null) {
            return "";
        }
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    public static boolean isValidJavaIdentifier(String value) {
        if (value == null || value.isEmpty() || !Character.isJavaIdentifierStart(value.charAt(0))) {
            return false;
        }
        for (int i = 1; i < value.length(); i++) {
            if (!Character.isJavaIdentifierPart(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    public static ReadResult read(Path path) throws IOException {
        long size = Files.size(path);
        if (size > MAX_FILE_SIZE) {
            throw new IOException(I18n.t("file.error.tooLarge"));
        }
        byte[] bytes = Files.readAllBytes(path);
        Charset charset = StandardCharsets.UTF_8;
        boolean bom = false;
        int offset = 0;
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            charset = StandardCharsets.UTF_8;
            bom = true;
            offset = 3;
        } else if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xFE) {
            charset = StandardCharsets.UTF_16LE;
            bom = true;
            offset = 2;
        } else if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFE && (bytes[1] & 0xFF) == 0xFF) {
            charset = StandardCharsets.UTF_16BE;
            bom = true;
            offset = 2;
        }
        String text;
        if (charset == StandardCharsets.UTF_8 && !bom) {
            try {
                text = decodeStrict(bytes, offset, bytes.length - offset, StandardCharsets.UTF_8);
            } catch (CharacterCodingException e) {
                Charset gb18030 = Charset.isSupported("GB18030") ? Charset.forName("GB18030") : Charset.forName("GBK");
                text = decodeStrict(bytes, 0, bytes.length, gb18030);
                charset = gb18030;
            }
        } else {
            text = decodeStrict(bytes, offset, bytes.length - offset, charset);
        }
        if (text.indexOf('\0') >= 0) {
            throw new IOException(I18n.t("file.error.binary"));
        }
        String lineSeparator = detectLineSeparator(text);
        text = normalizeNewlines(text);
        return new ReadResult(text, charset, lineSeparator, bom);
    }

    private static String decodeStrict(byte[] bytes, int offset, int length, Charset charset) throws CharacterCodingException {
        CharsetDecoder decoder = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        CharBuffer buffer = decoder.decode(ByteBuffer.wrap(bytes, offset, length));
        return buffer.toString();
    }

    private static String detectLineSeparator(String text) {
        int crlf = 0;
        int lf = 0;
        int cr = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\r') {
                if (i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    crlf++;
                    i++;
                } else {
                    cr++;
                }
            } else if (c == '\n') {
                lf++;
            }
        }
        if (crlf >= lf && crlf >= cr && crlf > 0) {
            return "\r\n";
        }
        if (cr > lf && cr > 0) {
            return "\r";
        }
        if (lf > 0) {
            return "\n";
        }
        return System.lineSeparator();
    }

    public static String normalizeNewlines(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }

    public static void write(Path path, String text, Charset charset, String lineSeparator, boolean bom) throws IOException {
        String newline = lineSeparator == null || lineSeparator.isEmpty() ? System.lineSeparator() : lineSeparator;
        String normalized = normalizeNewlines(text);
        String output = newline.equals("\n") ? normalized : normalized.replace("\n", newline);
        byte[] content = output.getBytes(charset);
        boolean writeBom = bom || charset.equals(StandardCharsets.UTF_16LE) || charset.equals(StandardCharsets.UTF_16BE);
        if (charset.equals(StandardCharsets.UTF_8) && writeBom) {
            byte[] withBom = new byte[content.length + 3];
            withBom[0] = (byte) 0xEF;
            withBom[1] = (byte) 0xBB;
            withBom[2] = (byte) 0xBF;
            System.arraycopy(content, 0, withBom, 3, content.length);
            content = withBom;
        } else if (charset.equals(StandardCharsets.UTF_16LE) && writeBom) {
            byte[] withBom = new byte[content.length + 2];
            withBom[0] = (byte) 0xFF;
            withBom[1] = (byte) 0xFE;
            System.arraycopy(content, 0, withBom, 2, content.length);
            content = withBom;
        } else if (charset.equals(StandardCharsets.UTF_16BE) && writeBom) {
            byte[] withBom = new byte[content.length + 2];
            withBom[0] = (byte) 0xFE;
            withBom[1] = (byte) 0xFF;
            System.arraycopy(content, 0, withBom, 2, content.length);
            content = withBom;
        }
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        writeAtomic(path, content);
    }

    /**
     * 先写入同目录临时文件并刷新到磁盘，再原子替换目标文件，避免保存过程中崩溃或断电留下半个文件。
     */
    public static void writeAtomic(Path target, byte[] content) throws IOException {
        if (target == null) {
            throw new IOException("target is null");
        }
        Path absolute = target.toAbsolutePath().normalize();
        Path parent = absolute.getParent();
        if (parent == null) {
            throw new IOException("target has no parent directory");
        }
        Files.createDirectories(parent);
        Path temp = Files.createTempFile(parent, ".jvp-", ".tmp");
        boolean moved = false;
        try {
            try (FileChannel channel = FileChannel.open(temp,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buffer = ByteBuffer.wrap(content);
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            try {
                Files.move(temp, absolute, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
            }
            moved = true;
        } finally {
            if (!moved) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // 清理失败不覆盖原始保存异常
                }
            }
        }
    }

    public static String lineSeparatorName(String lineSeparator) {
        if ("\r\n".equals(lineSeparator)) {
            return "CRLF";
        }
        if ("\r".equals(lineSeparator)) {
            return "CR";
        }
        return "LF";
    }

    public static String shortHash(String value) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 5; i++) {
                sb.append(String.format("%02x", hash[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(value.hashCode());
        }
    }

    public static Path localAppDataDir() {
        String override = System.getProperty("javacn.localAppDataDir", "").trim();
        if (!override.isEmpty()) {
            return Path.of(override).toAbsolutePath().normalize();
        }
        String local = System.getenv("LOCALAPPDATA");
        if (local != null && !local.isBlank()) {
            return Path.of(local, "JavaVisualProgramming");
        }
        return Path.of(System.getProperty("user.home"), ".javacn-editor");
    }
}
