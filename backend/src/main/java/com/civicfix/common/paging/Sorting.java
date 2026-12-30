package com.civicfix.common.paging;

import com.civicfix.common.errors.InvalidFieldException;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public final class Sorting {

    private Sorting() {}

    /** Accepts only listed properties, and adds the id so rows with equal values keep a fixed order. */
    public static Pageable allowOnly(Pageable pageable, Set<String> properties) {
        for (Sort.Order order : pageable.getSort()) {
            if (!properties.contains(order.getProperty())) {
                throw new InvalidFieldException("sort", "Cannot sort by this field.");
            }
        }
        return PageRequest.of(
                pageable.getPageNumber(), pageable.getPageSize(), pageable.getSort().and(Sort.by("id").descending()));
    }
}
