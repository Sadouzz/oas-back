package sn.oas.facturation.features.ordreTravail.service;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import sn.oas.facturation.features.ordreTravail.data.enums.TypeDocumentOt;
import sn.oas.facturation.shared.exception.BadRequestException;

import java.io.ByteArrayOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DocumentUploadValidatorTest {

    @Test
    void acceptsAnImageWhenExtensionAndSignatureMatch() {
        MockMultipartFile file = new MockMultipartFile("file", "photo.jpg", "image/jpeg",
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01});

        assertEquals(TypeDocumentOt.PHOTO, DocumentUploadValidator.validate(file, TypeDocumentOt.PHOTO).type());
    }

    @Test
    void rejectsContentThatDoesNotMatchTheDeclaredExtension() {
        MockMultipartFile file = new MockMultipartFile("file", "photo.jpg", "image/jpeg", "%PDF-1.7".getBytes());

        assertThrows(BadRequestException.class, () -> DocumentUploadValidator.validate(file, null));
    }

    @Test
    void acceptsOnlyDocxPackagesContainingTheMainDocument() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zip.write("<Types/>".getBytes());
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write("<document/>".getBytes());
            zip.closeEntry();
        }
        MockMultipartFile file = new MockMultipartFile("file", "rapport.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", bytes.toByteArray());

        assertEquals(TypeDocumentOt.DOCUMENT, DocumentUploadValidator.validate(file, TypeDocumentOt.DOCUMENT).type());
    }

    @Test
    void rejectsFilesOverTheConfiguredMaximum() {
        byte[] oversized = new byte[(int) DocumentUploadValidator.MAX_FILE_SIZE_BYTES + 1];
        MockMultipartFile file = new MockMultipartFile("file", "large.pdf", "application/pdf", oversized);

        assertThrows(BadRequestException.class, () -> DocumentUploadValidator.validate(file, null));
    }
}
