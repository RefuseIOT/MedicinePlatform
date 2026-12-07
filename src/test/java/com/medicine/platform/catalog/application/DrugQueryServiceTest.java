package com.medicine.platform.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.medicine.platform.catalog.domain.Drug;
import com.medicine.platform.catalog.domain.DrugStatus;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;

/**
 * 药品目录查询应用服务测试（Mockito，不起 Spring）。
 */
@ExtendWith(MockitoExtension.class)
class DrugQueryServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 10, 0);

    @Mock
    private DrugQueryPort drugQueryPort;

    private DrugQueryService drugQueryService;

    @BeforeEach
    void setUp() {
        drugQueryService = new DrugQueryService(drugQueryPort);
    }

    @Test
    void listDrugsPassesKeywordStatusAndPagination() {
        CurrentUser pharmacist = new CurrentUser(3L, Role.PHARMACIST, "药师");
        Drug drug = drug();
        when(drugQueryPort.listDrugs("阿莫", DrugStatus.ENABLED, 2, 10))
                .thenReturn(PageResponse.of(List.of(drug), 2, 10, 1));

        PageResponse<Drug> result = drugQueryService.listDrugs(pharmacist, " 阿莫 ", "ENABLED", 2, 10);

        assertThat(result.items()).containsExactly(drug);
        assertThat(result.page()).isEqualTo(2);
        assertThat(result.size()).isEqualTo(10);
        assertThat(result.total()).isEqualTo(1);
        verify(drugQueryPort).listDrugs("阿莫", DrugStatus.ENABLED, 2, 10);
    }

    @Test
    void listDrugsAllowsNullKeywordAndStatus() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        when(drugQueryPort.listDrugs(null, null, 1, 20))
                .thenReturn(PageResponse.of(List.of(), 1, 20, 0));

        PageResponse<Drug> result = drugQueryService.listDrugs(doctor, null, null, 1, 20);

        assertThat(result.items()).isEmpty();
        assertThat(result.total()).isEqualTo(0);
        verify(drugQueryPort).listDrugs(null, null, 1, 20);
    }

    @Test
    void listDrugsRejectsPatientRole() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");

        BizException exception = catchThrowableOfType(
                () -> drugQueryService.listDrugs(patient, null, null, 1, 20), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
    }

    @Test
    void listDrugsRejectsInvalidStatus() {
        CurrentUser pharmacist = new CurrentUser(3L, Role.PHARMACIST, "药师");

        BizException exception = catchThrowableOfType(
                () -> drugQueryService.listDrugs(pharmacist, null, "GONE", 1, 20), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40001);
    }

    private Drug drug() {
        return Drug.reconstitute(1L, "DRUG001", "阿莫西林胶囊", "0.25g×24粒",
                new BigDecimal("18.50"), true, DrugStatus.ENABLED, 0, NOW, NOW);
    }
}
