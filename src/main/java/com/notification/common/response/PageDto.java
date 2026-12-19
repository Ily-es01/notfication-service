package com.notification.common.response;

import java.util.List;
import org.springframework.data.domain.Page;

/** Format de pagination imposé par les conventions communes. */
public record PageDto<T>(
        List<T> content,
        long totalElements,
        int totalPages,
        int number,
        int size
) {
    public static <T> PageDto<T> de(Page<T> page) {
        return new PageDto<>(
                page.getContent(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.getNumber(),
                page.getSize());
    }
}