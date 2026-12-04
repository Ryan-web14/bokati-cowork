package com.sni.bokaticowork.features.document.documentMaster.service;

import com.sni.bokaticowork.features.document.documentMaster.dto.request.DocumentUploadMetadataRequest;
import com.sni.bokaticowork.features.document.documentMaster.enums.DocumentCategory;
import com.sni.bokaticowork.features.document.documentMaster.enums.DocumentOwnerType;
import com.sni.bokaticowork.features.document.documentMaster.model.Document;
import com.sni.bokaticowork.features.document.documentMaster.model.DocumentType;
import com.sni.bokaticowork.features.document.documentMaster.service.implementation.DocumentServiceImpl;
import com.sni.bokaticowork.features.document.kyc.service.support.KycPieceLinker;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Constructor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Statuts d'une entreprise deposes au KYC alors que leur type est classe LEGAL (04/12/2026). */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DocumentKycStatutesTest {

    @Mock private KycPieceLinker pieceLinker;
    @InjectMocks private DocumentServiceImpl service;

    private Object owner() throws Exception {
        Class<?> type = Class.forName(DocumentServiceImpl.class.getName() + "$OwnerResolution");
        Constructor<?> constructor = type.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        return constructor.newInstance(DocumentOwnerType.BUSINESS, 7L);
    }

    private Document statutes() {
        DocumentType type = DocumentType.builder().code("BUSINESS_STATUTES").name("Statuts entreprise").category(DocumentCategory.LEGAL).build();
        return Document.builder().code("DOC-1").documentType(type).category(DocumentCategory.LEGAL).build();
    }

    @Test
    @DisplayName("Depot par la route KYC : les statuts (LEGAL) sont rattaches a leur piece ; avant, 404 « Piece KYC introuvable »")
    void statutesUploadedThroughKycGetTheirPiece() throws Exception {
        ReflectionTestUtils.setField(service, "pieceLinker", pieceLinker);
        DocumentUploadMetadataRequest metadata = new DocumentUploadMetadataRequest();
        metadata.setKycSide("FRONT");
        Document document = statutes();

        ReflectionTestUtils.invokeMethod(service, "attachKycDocumentIfNeeded", document, owner(), metadata, null);

        verify(pieceLinker).link(eq(document), eq(DocumentOwnerType.BUSINESS), eq(7L), any());
    }

    @Test
    @DisplayName("Depot hors KYC (GED) : des statuts restent un document juridique, sans piece")
    void statutesUploadedElsewhereStayLegal() throws Exception {
        ReflectionTestUtils.setField(service, "pieceLinker", pieceLinker);

        ReflectionTestUtils.invokeMethod(service, "attachKycDocumentIfNeeded", statutes(), owner(), new DocumentUploadMetadataRequest(), null);

        verify(pieceLinker, never()).link(any(), any(), any(), any());
    }
}
