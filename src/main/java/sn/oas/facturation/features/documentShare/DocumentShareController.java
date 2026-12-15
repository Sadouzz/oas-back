package sn.oas.facturation.features.documentShare;

import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/document-shares")
@RequiredArgsConstructor
public class DocumentShareController {
    private final DocumentShareService service;

    @PostMapping("/factures/{id}")
    @PreAuthorize("@garageAccess.allowed('INVOICE_READ')")
    public ResponseEntity<DocumentShareService.Partage> facture(@PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.creer(true, id));
    }

    @PostMapping("/notes/{id}")
    @PreAuthorize("@garageAccess.allowed('PRICE_NOTE_READ')")
    public ResponseEntity<DocumentShareService.Partage> note(@PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.creer(false, id));
    }

    record Verification(String token, String telephone, String code) {}

    @PostMapping("/verification")
    public ResponseEntity<byte[]> verifier(@RequestBody Verification request) {
        byte[] pdf = service.verifier(request.token(), request.telephone(), request.code());
        if (pdf == null) return ResponseEntity.status(HttpStatus.FORBIDDEN).cacheControl(CacheControl.noStore()).body(new byte[0]);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF).body(pdf);
    }
}
