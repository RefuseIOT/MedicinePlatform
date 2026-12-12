package com.medicine.platform.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.medicine.platform.catalog.domain.Drug;
import com.medicine.platform.catalog.domain.DrugRepository;
import com.medicine.platform.catalog.domain.DrugStatus;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;

/**
 * 药品目录应用服务测试（Mockito，不起 Spring）。
 */
@ExtendWith(MockitoExtension.class)
class DrugAppServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 10, 0);

    @Mock
    private DrugRepository drugRepository;
    @Mock
    private DrugQueryPort drugQueryPort;

    private DrugAppService drugAppService;

    @BeforeEach
    void setUp() {
        drugAppService = new DrugAppService(drugRepository, drugQueryPort);
    }

    @Test
    void createDrugSucceeds() {
        CurrentUser pharmacist = pharmacist();
        when(drugQueryPort.findByCode("DRUG001")).thenReturn(Optional.empty());

        Drug result = drugAppService.createDrug(pharmacist, "DRUG001", "阿莫西林胶囊",
                "0.25g×24粒", new BigDecimal("18.50"), true);

        assertThat(result.getCode()).isEqualTo("DRUG001");
        assertThat(result.getName()).isEqualTo("阿莫西林胶囊");
        assertThat(result.getStatus()).isEqualTo(DrugStatus.ENABLED);
        assertThat(result.isPrescriptionRequired()).isTrue();
        assertThat(result.getVersion()).isZero();
        verify(drugRepository).insert(result);
    }

    @Test
    void createDrugGeneratesCodeWhenMissing() {
        CurrentUser pharmacist = pharmacist();
        when(drugQueryPort.findByCode(anyString())).thenReturn(Optional.empty());

        Drug result = drugAppService.createDrug(pharmacist, null, "阿莫西林胶囊",
                "0.25g×24粒", new BigDecimal("18.50"), true);

        assertThat(result.getCode()).isEqualTo("DRUG001");
        verify(drugRepository).insert(result);
    }

    @Test
    void createDrugRejectsDuplicateCode() {
        CurrentUser pharmacist = pharmacist();
        when(drugQueryPort.findByCode("DRUG001")).thenReturn(Optional.of(drug()));

        BizException exception = catchThrowableOfType(
                () -> drugAppService.createDrug(pharmacist, "DRUG001", "阿莫西林胶囊",
                        "0.25g×24粒", new BigDecimal("18.50"), true),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40905);
        verify(drugRepository, never()).insert(any());
    }

    @Test
    void createDrugRejectsNonPharmacistRole() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");

        BizException exception = catchThrowableOfType(
                () -> drugAppService.createDrug(doctor, "DRUG001", "阿莫西林胶囊",
                        "0.25g×24粒", new BigDecimal("18.50"), true),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(drugQueryPort, never()).findByCode(anyString());
        verify(drugRepository, never()).insert(any());
    }

    @Test
    void updateCatalogSucceeds() {
        CurrentUser pharmacist = pharmacist();
        Drug drug = drug();
        when(drugRepository.findById(1L)).thenReturn(Optional.of(drug));
        when(drugRepository.updateWithVersion(drug, 0)).thenReturn(true);

        Drug result = drugAppService.updateCatalog(pharmacist, 1L, "阿莫西林分散片",
                "0.25g×12片", false, 0);

        assertThat(result.getName()).isEqualTo("阿莫西林分散片");
        assertThat(result.getSpecification()).isEqualTo("0.25g×12片");
        assertThat(result.isPrescriptionRequired()).isFalse();
        assertThat(result.getVersion()).isEqualTo(1);
    }

    @Test
    void changeStatusSucceeds() {
        CurrentUser pharmacist = pharmacist();
        Drug drug = drug();
        when(drugRepository.findById(1L)).thenReturn(Optional.of(drug));
        when(drugRepository.updateWithVersion(drug, 0)).thenReturn(true);

        Drug result = drugAppService.changeStatus(pharmacist, 1L, DrugStatus.DISABLED, 0);

        assertThat(result.getStatus()).isEqualTo(DrugStatus.DISABLED);
        assertThat(result.getVersion()).isEqualTo(1);
    }

    @Test
    void changePriceSucceeds() {
        CurrentUser pharmacist = pharmacist();
        Drug drug = drug();
        when(drugRepository.findById(1L)).thenReturn(Optional.of(drug));
        when(drugRepository.updateWithVersion(drug, 0)).thenReturn(true);

        Drug result = drugAppService.changePrice(pharmacist, 1L, new BigDecimal("20.00"), 0);

        assertThat(result.getUnitPrice()).isEqualByComparingTo("20.00");
        assertThat(result.getVersion()).isEqualTo(1);
    }

    @Test
    void updateCatalogThrowsVersionConflictWhenUpdateAffectsZeroRows() {
        CurrentUser pharmacist = pharmacist();
        Drug drug = drug();
        when(drugRepository.findById(1L)).thenReturn(Optional.of(drug));
        when(drugRepository.updateWithVersion(drug, 0)).thenReturn(false);

        BizException exception = catchThrowableOfType(
                () -> drugAppService.updateCatalog(pharmacist, 1L, "阿莫西林分散片",
                        "0.25g×12片", false, 0),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40902);
    }

    @Test
    void updateCatalogThrowsVersionConflictWhenDomainVersionMismatch() {
        CurrentUser pharmacist = pharmacist();
        Drug drug = drug();
        when(drugRepository.findById(1L)).thenReturn(Optional.of(drug));

        BizException exception = catchThrowableOfType(
                () -> drugAppService.updateCatalog(pharmacist, 1L, "阿莫西林分散片",
                        "0.25g×12片", false, 1),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40902);
        verify(drugRepository, never()).updateWithVersion(any(), anyInt());
    }

    @Test
    void updateCatalogRejectsWhenDrugNotFound() {
        CurrentUser pharmacist = pharmacist();
        when(drugRepository.findById(99L)).thenReturn(Optional.empty());

        BizException exception = catchThrowableOfType(
                () -> drugAppService.updateCatalog(pharmacist, 99L, "阿莫西林分散片",
                        "0.25g×12片", false, 0),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40401);
        verify(drugRepository, never()).updateWithVersion(any(), anyInt());
    }

    @Test
    void changeStatusRejectsNonPharmacistRole() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");

        BizException exception = catchThrowableOfType(
                () -> drugAppService.changeStatus(patient, 1L, DrugStatus.DISABLED, 0),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(drugRepository, never()).findById(anyLong());
    }

    private CurrentUser pharmacist() {
        return new CurrentUser(3L, Role.PHARMACIST, "药师");
    }

    private Drug drug() {
        return Drug.reconstitute(1L, "DRUG001", "阿莫西林胶囊", "0.25g×24粒",
                new BigDecimal("18.50"), true, DrugStatus.ENABLED, 0, NOW, NOW);
    }
}
