package com.medicine.platform.catalog.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.medicine.platform.catalog.domain.Department;

/**
 * 科室仓储实现的委托测试（mock Mapper，不起 Spring 上下文）。
 */
class DepartmentRepositoryImplTest {

    @Test
    void findAllEnabledDelegatesToMapper() {
        DepartmentMapper mapper = mock(DepartmentMapper.class);
        List<Department> expected = List.of(new Department(1L, "内科", 10));
        when(mapper.findAllEnabled()).thenReturn(expected);

        DepartmentRepositoryImpl repository = new DepartmentRepositoryImpl(mapper);

        assertThat(repository.findAllEnabled()).isSameAs(expected);
    }

    @Test
    void findAllEnabledReturnsEmptyListWhenNoData() {
        DepartmentMapper mapper = mock(DepartmentMapper.class);
        when(mapper.findAllEnabled()).thenReturn(List.of());

        DepartmentRepositoryImpl repository = new DepartmentRepositoryImpl(mapper);

        assertThat(repository.findAllEnabled()).isEmpty();
    }
}
