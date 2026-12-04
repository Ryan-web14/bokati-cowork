package com.sni.bokaticowork.features.subscription.subscription.service.support;

import com.sni.bokaticowork.core.exception.customs.BadRequestException;
import com.sni.bokaticowork.features.client.customer.model.Customer;
import com.sni.bokaticowork.features.company.model.BusinessEntity;
import com.sni.bokaticowork.features.document.documentMaster.enums.DocumentOwnerType;
import com.sni.bokaticowork.features.document.kyc.KycCaseStatus;
import com.sni.bokaticowork.features.document.kyc.model.KycCase;
import com.sni.bokaticowork.features.document.kyc.repository.KycCaseRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Niveau KYC d'un client entreprise : son dossier ou celui de l'entreprise rattachee (04/12/2026). */
class SubscriberKycLevelGuardTest {

    private final KycCaseRepository cases = mock(KycCaseRepository.class);
    private final SubscriberKycLevelGuard guard = new SubscriberKycLevelGuard(cases);

    private void approved(DocumentOwnerType type, long ownerId, int level) {
        when(cases.findFirstByOwnerTypeAndOwnerIdOrderByStartedAtDesc(type, ownerId))
                .thenReturn(Optional.of(KycCase.builder().status(KycCaseStatus.APPROVED).kycLevel(level).build()));
    }

    private SubscriptionOwnerResolver.Owner customer(BusinessEntity company) {
        Customer customer = Customer.builder().id(10L).businessEntity(company).build();
        return new SubscriptionOwnerResolver.Owner("CUS-1", null, customer, null);
    }

    @Test
    @DisplayName("Client au niveau 1 rattache a une entreprise au niveau 3 : la domiciliation (niveau 2) passe")
    void theLinkedCompanyLevelCounts() {
        approved(DocumentOwnerType.CUSTOMER, 10L, 1);
        approved(DocumentOwnerType.BUSINESS, 20L, 3);

        assertThatCode(() -> guard.require(2, customer(BusinessEntity.builder().id(20L).build()), "service « Domiciliation »"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Sans entreprise rattachee, ou entreprise sous le niveau, le refus reste")
    void withoutALinkedCompanyTheCustomerLevelDecides() {
        approved(DocumentOwnerType.CUSTOMER, 10L, 1);
        approved(DocumentOwnerType.BUSINESS, 20L, 1);

        assertThatThrownBy(() -> guard.require(2, customer(null), "service « Domiciliation »"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> guard.require(2, customer(BusinessEntity.builder().id(20L).build()), "service « Domiciliation »"))
                .isInstanceOf(BadRequestException.class);
    }
}
