package com.medicine.platform.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.medicine.platform.catalog.domain.DepartmentRepository;
import com.medicine.platform.catalog.domain.Doctor;
import com.medicine.platform.catalog.domain.DoctorProfileRepository;
import com.medicine.platform.common.api.PageQuery;
import com.medicine.platform.common.api.PageResponse;

/**
 * 医生目录查询分页钳制测试。
 */
@ExtendWith(MockitoExtension.class)
class CatalogQueryServiceTest {

    @Mock
    private DepartmentRepository departmentRepository;
    @Mock
    private DoctorProfileRepository doctorProfileRepository;

    private CatalogQueryService service;

    @BeforeEach
    void setUp() {
        service = new CatalogQueryService(departmentRepository, doctorProfileRepository);
    }

    @Test
    void listDoctorsClampsNonPositivePageAndOversizedSize() {
        when(doctorProfileRepository.countDoctors(1L)).thenReturn(0L);
        when(doctorProfileRepository.findDoctors(1L, 0, PageQuery.MAX_SIZE)).thenReturn(List.of());

        PageResponse<Doctor> result = service.listDoctors(1L, 0, 1000);

        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(PageQuery.MAX_SIZE);
        verify(doctorProfileRepository).findDoctors(1L, 0, PageQuery.MAX_SIZE);
    }
}
