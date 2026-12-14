package io.github.luisfcalmeida.adoptionplatform.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * One page of a list. Our own record instead of Spring's {@code Page}, so the JSON shape is stable and documented.
 *
 * @param content       the items on this page
 * @param page          the page number, starting at 0
 * @param size          the requested page size
 * @param totalElements how many items there are across all pages
 * @param totalPages    how many pages there are
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <E, T> PageResponse<T> from(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(page.getContent().stream().map(mapper).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
