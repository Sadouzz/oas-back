package sn.oas.facturation.features.ordreTravail.service;

import org.springframework.web.multipart.MultipartFile;
import sn.oas.facturation.features.ordreTravail.data.enums.TypeDocumentOt;
import sn.oas.facturation.shared.exception.BadRequestException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

final class DocumentUploadValidator {

    static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024;
    private static final long MAX_EXPANDED_ARCHIVE_BYTES = 25L * 1024 * 1024;
    private static final Set<String> PHOTO_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    private static final Set<String> DOCUMENT_EXTENSIONS = Set.of("pdf", "docx", "txt", "xlsx");

    private DocumentUploadValidator() {}

    static ValidatedFile validate(MultipartFile file, TypeDocumentOt requestedType) {
        if (file == null || file.isEmpty()) throw new BadRequestException("Le fichier à uploader est obligatoire.");
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BadRequestException("Chaque fichier doit faire au maximum 10 Mo.");
        }

        String filename = safeFilename(file.getOriginalFilename());
        String extension = extensionOf(filename);
        if (!PHOTO_EXTENSIONS.contains(extension) && !DOCUMENT_EXTENSIONS.contains(extension)) {
            throw new BadRequestException("Format de fichier non autorisé. Formats permis : JPG, PNG, WEBP, PDF, DOCX, TXT et XLSX.");
        }

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException exception) {
            throw new BadRequestException("Le fichier transmis est illisible.");
        }
        TypeDocumentOt detectedType = PHOTO_EXTENSIONS.contains(extension)
                ? TypeDocumentOt.PHOTO
                : extension.equals("pdf") ? TypeDocumentOt.PDF : TypeDocumentOt.DOCUMENT;
        if (requestedType != null && requestedType != detectedType) {
            throw new BadRequestException("Le type déclaré ne correspond pas au format du fichier.");
        }
        validateContent(extension, content);
        return new ValidatedFile(filename, content, detectedType);
    }

    private static String safeFilename(String filename) {
        if (filename == null || filename.isBlank()) throw new BadRequestException("Le nom du fichier est obligatoire.");
        String normalized = filename.replace('\\', '/');
        String basename = normalized.substring(normalized.lastIndexOf('/') + 1).trim();
        if (basename.isBlank() || basename.length() > 180 || basename.equals(".") || basename.equals("..")) {
            throw new BadRequestException("Le nom du fichier n'est pas valide.");
        }
        return basename;
    }

    private static String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot <= 0 || dot == filename.length() - 1) throw new BadRequestException("L'extension du fichier est obligatoire.");
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static void validateContent(String extension, byte[] bytes) {
        boolean valid = switch (extension) {
            case "jpg", "jpeg" -> startsWith(bytes, 0xFF, 0xD8, 0xFF);
            case "png" -> startsWith(bytes, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A);
            case "webp" -> startsWithAscii(bytes, "RIFF") && startsWithAscii(bytes, 8, "WEBP");
            case "pdf" -> startsWithAscii(bytes, "%PDF-");
            case "txt" -> isUtf8Text(bytes);
            case "docx" -> isOfficeZip(bytes, "word/document.xml");
            case "xlsx" -> isOfficeZip(bytes, "xl/workbook.xml");
            default -> false;
        };
        if (!valid) throw new BadRequestException("Le contenu du fichier ne correspond pas à son extension.");
    }

    private static boolean startsWith(byte[] bytes, int... signature) {
        if (bytes.length < signature.length) return false;
        for (int index = 0; index < signature.length; index++) {
            if ((bytes[index] & 0xFF) != signature[index]) return false;
        }
        return true;
    }

    private static boolean startsWithAscii(byte[] bytes, String value) {
        return startsWithAscii(bytes, 0, value);
    }

    private static boolean startsWithAscii(byte[] bytes, int offset, String value) {
        if (bytes.length < offset + value.length()) return false;
        for (int index = 0; index < value.length(); index++) {
            if (bytes[offset + index] != (byte) value.charAt(index)) return false;
        }
        return true;
    }

    private static boolean isUtf8Text(byte[] bytes) {
        if (bytes.length == 0) return false;
        try {
            StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes));
        } catch (Exception exception) {
            return false;
        }
        for (byte value : bytes) {
            int unsigned = value & 0xFF;
            if (unsigned == 0 || (unsigned < 0x20 && unsigned != '\n' && unsigned != '\r' && unsigned != '\t' && unsigned != '\f')) {
                return false;
            }
        }
        return true;
    }

    private static boolean isOfficeZip(byte[] bytes, String requiredEntry) {
        if (!startsWith(bytes, 0x50, 0x4B, 0x03, 0x04)) return false;
        boolean hasContentTypes = false;
        boolean hasRequiredEntry = false;
        int entryCount = 0;
        long expandedBytes = 0;
        byte[] buffer = new byte[8192];
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++entryCount > 1000) return false;
                hasContentTypes |= entry.getName().equals("[Content_Types].xml");
                hasRequiredEntry |= entry.getName().equals(requiredEntry);
                int read;
                while ((read = zip.read(buffer)) != -1) {
                    expandedBytes += read;
                    if (expandedBytes > MAX_EXPANDED_ARCHIVE_BYTES) return false;
                }
                zip.closeEntry();
            }
        } catch (IOException exception) {
            return false;
        }
        return hasContentTypes && hasRequiredEntry;
    }

    record ValidatedFile(String filename, byte[] content, TypeDocumentOt type) {}
}
