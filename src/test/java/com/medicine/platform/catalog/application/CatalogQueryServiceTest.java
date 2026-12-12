package com.medicine.platform.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.medicine.platform.catalog.domain.DepartmentRepository;
import com.medicine.platform.catalog.domain.Doctor;
import com.medicine.platform.catalog.domain.DoctorDetail;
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
    @Mock
    private DoctorRatingPort doctorRatingPort;

    private CatalogQueryService service;

    @BeforeEach
    void setUp() {
        service = new CatalogQueryService(departmentRepository, doctorProfileRepository,
                doctorRatingPort);
    }

    @Test
    void listDoctorsClampsNonPositivePageAndOversizedSize() {
        when(doctorProfileRepository.countDoctors(1L, null, null, null, null)).thenReturn(0L);
        when(doctorProfileRepository.findDoctors(1L, null, null, null, null, "comprehensive", 0, PageQuery.MAX_SIZE)).thenReturn(List.of());
        when(doctorRatingPort.summarize(List.of())).thenReturn(Map.of());

        PageResponse<Doctor> result = service.listDoctors(1L, 0, 1000);

        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(PageQuery.MAX_SIZE);
        verify(doctorProfileRepository).findDoctors(1L, null, null, null, null, "comprehensive", 0, PageQuery.MAX_SIZE);
    }

    @Test
    void listDoctorsEnrichesRatingFromPort() {
        Doctor raw = new Doctor(2L, "李医生", 1L, "内科", "主任医师",
                "慢性咳嗽", "河北省人民医院", "三甲", new BigDecimal("49.00"), true, null, 0);
        when(doctorProfileRepository.countDoctors(1L, null, null, null, null)).thenReturn(1L);
        when(doctorProfileRepository.findDoctors(1L, null, null, null, null, "comprehensive", 0, 20)).thenReturn(List.of(raw));
        when(doctorRatingPort.summarize(List.of(2L))).thenReturn(Map.of(
                2L, new DoctorRatingPort.DoctorRating(new BigDecimal("4.50"), 3)));

        Doctor enriched = service.listDoctors(1L, 1, 20).items().get(0);

        assertThat(enriched.ratingAverage()).isEqualByComparingTo("4.50");
        assertThat(enriched.ratingCount()).isEqualTo(3);
    }

    @Test
    void getDoctorDetailEnrichesRating() {
        DoctorDetail raw = new DoctorDetail(2L, "李医生", 1L, "内科", "主任医师",
                "慢性咳嗽", "呼吸科简介", "河北省人民医院", "三甲", new BigDecimal("49.00"), true, null, 0);
        when(doctorProfileRepository.findDoctorDetail(2L)).thenReturn(Optional.of(raw));
        when(doctorRatingPort.summarize(List.of(2L))).thenReturn(Map.of(
                2L, new DoctorRatingPort.DoctorRating(new BigDecimal("4.50"), 3)));

        DoctorDetail detail = service.getDoctorDetail(2L);

        assertThat(detail.introduction()).isEqualTo("呼吸科简介");
        assertThat(detail.ratingAverage()).isEqualByComparingTo("4.50");
        assertThat(detail.ratingCount()).isEqualTo(3);
    }
}
